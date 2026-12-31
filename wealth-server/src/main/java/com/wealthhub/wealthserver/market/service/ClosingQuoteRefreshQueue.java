package com.wealthhub.wealthserver.market.service;

import com.wealthhub.wealthserver.trade.HsbcTradeService.TradesImported;
import com.wealthhub.wealthserver.trade.PortfolioDailySnapshotService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.event.TransactionalEventListener;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "wealth.quotes.refresh-enabled", havingValue = "true")
public class ClosingQuoteRefreshQueue {
    private static final String QUEUE = "wealth.closing-quotes.refresh";
    private static final Logger log = LoggerFactory.getLogger(ClosingQuoteRefreshQueue.class);
    private final ClosingQuoteMapper store;
    private final RabbitTemplate rabbit;
    private final ClosingQuoteSnapshotService snapshots;
    private final PortfolioDailySnapshotService portfolios;

    public ClosingQuoteRefreshQueue(RabbitTemplate rabbit, ClosingQuoteSnapshotService snapshots, ClosingQuoteMapper store,
                                    PortfolioDailySnapshotService portfolios) {
        this.store = store;
        this.rabbit = rabbit;
        this.snapshots = snapshots;
        this.portfolios = portfolios;
    }

    @Bean
    Queue closingQuoteQueue() {
        return QueueBuilder.durable(QUEUE).ttl(600_000).maxLength(1)
                .withArgument("x-single-active-consumer", true).build();
    }

    @Async
    @TransactionalEventListener
    public void afterImport(TradesImported event) {
        enqueue();
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 30 16 * * MON-FRI", zone = "America/New_York")
    public void enqueue() {
        try {
            rabbit.convertAndSend("", QUEUE, "refresh", message -> {
                message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                return message;
            });
        } catch (AmqpException error) {
            log.warn("Closing quote refresh could not be queued. The next scheduled check will retry.");
        }
    }

    @RabbitListener(queues = QUEUE, concurrency = "1", ackMode = "AUTO")
    public void refresh(String signal) {
        try {
            recordRefreshStart();
            snapshots.refresh();
            reconcilePortfolios();
        } catch (RuntimeException error) {
            throw new org.springframework.amqp.AmqpRejectAndDontRequeueException(
                    "Closing quote refresh failed. The next scheduled check will retry.", error);
        }
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT5M")
    public void retryUnpublishedSession() {
        if (snapshots.needsCatchUp()) enqueue();
    }

    @Scheduled(fixedDelayString = "PT15M", initialDelayString = "PT1M")
    public void reconcilePortfolios() {
        try {
            portfolios.reconcile();
        } catch (RuntimeException error) {
            log.warn("Portfolio history reconciliation could not run.", error);
        }
    }

    private void recordRefreshStart() {
        try {
            store.recordRefreshStart();
        } catch (org.springframework.dao.DataAccessException error) {
            log.warn("Closing quote refresh start could not be recorded.", error);
        }
    }
}
