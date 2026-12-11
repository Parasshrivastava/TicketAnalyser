package com.Rps.TicketAnalyser.Repository;

import com.Rps.TicketAnalyser.model.TicketResult;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class TicketResultStore {

    private final Map<String, TicketResult> results = new ConcurrentHashMap<>();

    public void save(TicketResult result) {
        results.put(result.ticketId(), result);
    }

    public Optional<TicketResult> find(String ticketId) {
        return Optional.ofNullable(results.get(ticketId));
    }

    public int size() {
        return results.size();
    }
}
