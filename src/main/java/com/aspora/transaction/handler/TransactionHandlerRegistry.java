package com.aspora.transaction.handler;

import com.aspora.transaction.model.TransactionType;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

// Spring hands us every TransactionHandler bean; we index them by type
@Component
public class TransactionHandlerRegistry {

    private final Map<TransactionType, TransactionHandler> handlers = new EnumMap<>(TransactionType.class);

    public TransactionHandlerRegistry(List<TransactionHandler> allHandlers) {
        for (TransactionHandler h : allHandlers) {
            handlers.put(h.type(), h);
        }
    }

    public TransactionHandler get(TransactionType type) {
        TransactionHandler handler = null;
        if (type != null) {
            handler = handlers.get(type);
        }
        if (handler == null) {
            throw new IllegalArgumentException("Unsupported transaction type " + type + ", supported: " + handlers.keySet());
        }
        return handler;
    }
}
