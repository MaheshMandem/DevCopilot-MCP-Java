package com.mahesh.devassistant.service;

import com.mahesh.devassistant.repository.IndexedCodeUnitRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DevDataSeeder implements CommandLineRunner {

    private final AstAwareCodeIndexerService indexer;
    private final IndexedCodeUnitRepository repository;

    public DevDataSeeder(AstAwareCodeIndexerService indexer, IndexedCodeUnitRepository repository) {
        this.indexer = indexer;
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        if (repository.count() > 0) return;

        indexer.indexFile("core-ledger/service/TransferService.java", """
                package com.fincore.ledger.service;

                public class TransferService {
                    public void executeIdempotentTransfer(String idempotencyKey, String fromAcct, String toAcct, long amount) {
                        // Acquires pessimistic lock in deterministic account ID order to prevent deadlocks
                        // Persists balanced DEBIT + CREDIT ledger lines and outbox event in one ACID commit
                    }

                    public void verifyBalancedJournal(long debits, long credits) {
                        if (debits != credits) throw new IllegalStateException("Unbalanced double-entry journal");
                    }
                }
                """);

        indexer.indexFile("payment-orchestrator/service/PaymentSagaService.java", """
                package com.fincore.payment.service;

                public class PaymentSagaService {
                    public void orchestratePayment(String sagaId) {
                        // State machine: INITIATED -> RESERVED -> SCORED -> SETTLED / COMPENSATED
                        // Uses Resilience4j circuit breaker on external rail client and routes failures to DLQ
                    }
                }
                """);

        indexer.indexFile("docs/ARCHITECTURE.md", """
                # Outbox & Saga Pattern
                Transactional Outbox guarantees that PostgreSQL/Oracle writes and Apache Kafka publication never diverge.
                # Idempotency Policy
                All payment POST APIs require an Idempotency-Key header cached in Redis and enforced via unique DB constraints.
                """);
    }
}
