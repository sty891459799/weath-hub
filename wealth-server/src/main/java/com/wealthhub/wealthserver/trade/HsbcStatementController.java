package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.trade.dto.ImportedTrade;
import com.wealthhub.wealthserver.trade.dto.StatementPreview;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;
import java.security.Principal;

@RestController
@RequestMapping("/api/v1/trades/hsbc")
public class HsbcStatementController {
    private final HsbcStatementService service;

    private final HsbcTradeService trades;

    public HsbcStatementController(HsbcStatementService service, HsbcTradeService trades) {
        this.service = service;
        this.trades = trades;
    }

    @PostMapping("/confirm")
    public HsbcTradeService.ImportResult confirm(Principal principal, @RequestBody List<StatementPreview.Row> rows) {
        return trades.save(principal.getName(), rows);
    }

    @GetMapping("/trades")
    public List<ImportedTrade> trades(Principal principal) {
        return trades.list(principal.getName());
    }

    @PostMapping(value = "/preview", consumes = "multipart/form-data")
    public StatementPreview preview(@RequestParam("file") MultipartFile file) {
        if (file.getSize() > 15L * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        }
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        try {
            return service.preview(file.getBytes());
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }
}
