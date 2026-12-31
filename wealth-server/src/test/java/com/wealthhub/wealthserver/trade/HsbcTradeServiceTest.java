package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.trade.dto.StatementPreview;
import com.wealthhub.wealthserver.trade.dto.StatementPreview.Row;
import com.wealthhub.wealthserver.user.SysUser;
import com.wealthhub.wealthserver.user.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class HsbcTradeServiceTest {
    private final HsbcTradeMapper trades = mock(HsbcTradeMapper.class);
    private final SysUserMapper users = mock(SysUserMapper.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
    private final SimpleTransactionStatus transaction = new SimpleTransactionStatus();
    private HsbcTradeService service;

    @BeforeEach
    void setUp() {
        var user = new SysUser();
        user.setId(7L);
        user.setEnabled(true);
        when(users.findByUsername("demo")).thenReturn(user);
        when(manager.getTransaction(any())).thenReturn(transaction);
        var proxy = new ProxyFactory(new HsbcTradeService(trades, users, events));
        var interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(manager);
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        proxy.addAdvice(interceptor);
        service = (HsbcTradeService) proxy.getProxy();
    }

    @Test
    void previewDistinguishesDuplicatesAndConflictsWithoutWriting() {
        var candidates = List.of(row("A", "100"), row("B", "100"), row("C", "100"));
        when(trades.findByRefs(7L, candidates.stream().map(Row::sourceRef).toList()))
                .thenReturn(List.of(row("A", "100.00"), row("B", "101")));

        var result = service.checkPreview("demo",
                new StatementPreview(candidates, 0, StatementPreview.Status.SUCCESS, 0, 0, 0, 0));

        assertEquals(candidates, result.rows());
        assertEquals(List.of(candidates.get(0).sourceRef()), result.duplicateRefs());
        assertEquals(List.of(candidates.get(1).sourceRef()), result.conflictRefs());
        verify(trades, never()).insert(anyLong(), any(), anyString());
        verifyNoInteractions(events);
    }

    @Test
    void insertsNewTradeAndPublishesRefresh() {
        var row = row("A", "100");
        assertEquals(new HsbcTradeService.ImportResult(1, 0), service.save("demo", List.of(row)));
        verify(trades).insert(7L, row, "PDF");
        verify(events).publishEvent(new HsbcTradeService.TradesImported());
        verify(manager).commit(transaction);
    }

    @Test
    void skipsIdenticalTradeWithoutPublishingRefresh() {
        var row = row("A", "100");
        doThrow(new DuplicateKeyException("duplicate")).when(trades).insert(7L, row, "PDF");
        when(trades.findForUpdate(7L, row.sourceRef())).thenReturn(row("A", "100.00"));

        assertEquals(new HsbcTradeService.ImportResult(0, 1), service.save("demo", List.of(row)));
        verifyNoInteractions(events);
        verify(manager).commit(transaction);
    }

    @Test
    void conflictAfterInsertTriggersTransactionRollback() {
        var first = row("A", "100");
        var conflict = row("B", "100");
        doThrow(new DuplicateKeyException("duplicate")).when(trades).insert(7L, conflict, "PDF");
        when(trades.findForUpdate(7L, conflict.sourceRef())).thenReturn(row("B", "101"));

        var error = assertThrows(ResponseStatusException.class, () -> service.save("demo", List.of(conflict, first)));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        var order = inOrder(trades);
        order.verify(trades).insert(7L, first, "PDF");
        order.verify(trades).insert(7L, conflict, "PDF");
        verify(manager).rollback(transaction);
        verify(manager, never()).commit(any());
        verifyNoInteractions(events);
    }

    @Test
    void rejectsEmptyBatchBeforeLookingUpUser() {
        var error = assertThrows(ResponseStatusException.class, () -> service.save("demo", List.of()));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(users, trades, events);
    }

    @Test
    void manualDeletePublishesOnlyItsOwnEvent() {
        when(trades.deleteManual(7L, "MANUAL:demo")).thenReturn(1);
        service.deleteManual("demo", "MANUAL:demo");
        verify(events).publishEvent(new HsbcTradeService.ManualTradeDeleted(7L));
        verifyNoMoreInteractions(events);
        verify(manager).commit(transaction);
    }

    @Test
    void missingManualTradeDoesNotPublishAnEvent() {
        var error = assertThrows(ResponseStatusException.class,
                () -> service.deleteManual("demo", "MANUAL:missing"));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(events);
    }

    private static Row row(String ref, String price) {
        var day = LocalDate.of(2026, 1, 20);
        return new Row("MSFT", "BUY", day, day.plusDays(1), price, 1, price, "HSBC:" + ref);
    }
}
