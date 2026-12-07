package com.example.tcclab;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
@Profile("(inventory & !wallet & !coordinator) | (wallet & !inventory & !coordinator)")
@DependsOnDatabaseInitialization
class ResourceBranch {

    private final JdbcClient jdbc;
    private final long initialCapacity;

    ResourceBranch(JdbcClient jdbc, @Value("${app.tcc.capacity}") long initialCapacity) {
        this.jdbc = jdbc;
        this.initialCapacity = initialCapacity;
    }

    @PostConstruct
    void initializeResource() {
        jdbc.sql("INSERT INTO tcc_resource VALUES (1, ?, 0, 0) ON CONFLICT DO NOTHING")
                .param(initialCapacity).update();
    }

    @Transactional
    public void reserve(UUID id, long amount) {
        lockResource();
        var branch = find(id, amount);
        if (branch == Status.CANCELLED) {
            throw conflict("分支已回滚，拒绝迟到的 Try");
        }
        if (branch != null) {
            return;
        }
        int updated = jdbc.sql("""
                UPDATE tcc_resource SET available = available - ?, frozen = frozen + ?
                WHERE id = 1 AND available >= ?
                """).params(amount, amount, amount).update();
        if (updated == 0) {
            throw conflict("可用资源不足");
        }
        insert(id, amount, Status.TRIED);
    }

    @Transactional
    public void confirm(UUID id, long amount) {
        lockResource();
        var branch = find(id, amount);
        if (branch == Status.CONFIRMED) {
            return;
        }
        if (branch != Status.TRIED) {
            throw conflict("分支没有可确认的预留");
        }
        jdbc.sql("UPDATE tcc_resource SET frozen = frozen - ?, consumed = consumed + ? WHERE id = 1")
                .params(amount, amount).update();
        update(id, Status.CONFIRMED);
    }

    @Transactional
    public void cancel(UUID id, long amount) {
        lockResource();
        var branch = find(id, amount);
        if (branch == Status.CONFIRMED) {
            throw conflict("分支已确认，拒绝回滚");
        }
        if (branch == null) {
            // 空回滚保留墓碑，使后到的 Try 无法冻结资源。
            insert(id, amount, Status.CANCELLED);
        } else if (branch == Status.TRIED) {
            jdbc.sql("UPDATE tcc_resource SET frozen = frozen - ?, available = available + ? WHERE id = 1")
                    .params(amount, amount).update();
            update(id, Status.CANCELLED);
        }
    }

    View resource() {
        return jdbc.sql("SELECT available, frozen, consumed FROM tcc_resource WHERE id = 1")
                .query(View.class).single();
    }

    private void lockResource() {
        jdbc.sql("SELECT id FROM tcc_resource WHERE id = 1 FOR UPDATE").query(Integer.class).single();
    }

    private Status find(UUID id, long amount) {
        if (amount <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "资源数量必须大于零");
        }
        return jdbc.sql("SELECT amount, status FROM tcc_branch WHERE transaction_id = ?").param(id)
                .query((row, index) -> {
                    if (row.getLong("amount") != amount) {
                        throw conflict("分支重试须复用原始数量");
                    }
                    return Status.valueOf(row.getString("status"));
                }).optional().orElse(null);
    }

    private void insert(UUID id, long amount, Status status) {
        jdbc.sql("INSERT INTO tcc_branch (transaction_id, amount, status) VALUES (?, ?, ?)")
                .params(id, amount, status.name()).update();
    }

    private void update(UUID id, Status status) {
        jdbc.sql("UPDATE tcc_branch SET status = ? WHERE transaction_id = ?")
                .params(status.name(), id).update();
    }

    private static ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }

    enum Status { TRIED, CONFIRMED, CANCELLED }

    record View(long available, long frozen, long consumed) {
    }
}
