package com.Rps.TicketAnalyser.Repository;


import com.Rps.TicketAnalyser.domain.Batch;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class BatchRegistry {

    private final Map<String, Batch> batches = new ConcurrentHashMap<>();

    public void register(Batch batch) {
        batches.put(batch.id(), batch);
    }

    public Optional<Batch> find(String batchId) {
        return Optional.ofNullable(batches.get(batchId));
    }
}
