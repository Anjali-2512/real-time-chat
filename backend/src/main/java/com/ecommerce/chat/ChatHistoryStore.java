package com.ecommerce.chat;

import com.ecommerce.chat.dto.ChatMessagePayload;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import org.springframework.stereotype.Component;

@Component
public class ChatHistoryStore {

    private static final int MAX = 400;

    private final ConcurrentLinkedDeque<ChatMessagePayload> groupTail = new ConcurrentLinkedDeque<>();

    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    public void appendGroup(ChatMessagePayload message) {
        Objects.requireNonNull(message);
        lock.writeLock().lock();
        try {
            groupTail.addLast(message);
            while (groupTail.size() > MAX) {
                groupTail.removeFirst();
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    public List<ChatMessagePayload> recentGroup(int limit) {
        int capped = Math.max(1, Math.min(limit, MAX));
        lock.readLock().lock();
        try {
            if (groupTail.isEmpty()) {
                return List.of();
            }
            ArrayList<ChatMessagePayload> list = new ArrayList<>(groupTail);
            List<ChatMessagePayload> subset =
                    list.size() <= capped
                            ? list
                            : new ArrayList<>(list.subList(list.size() - capped, list.size()));
            return Collections.unmodifiableList(subset);
        } finally {
            lock.readLock().unlock();
        }
    }
}
