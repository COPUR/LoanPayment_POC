package com.alico.generaltransactionservices.domain.port.out;

import com.alico.generaltransactionservices.domain.model.Event;
import java.util.List;

public interface EventRepositoryPort {
    Event save(Event event);
    List<Event> findByStatus(String status);
}
