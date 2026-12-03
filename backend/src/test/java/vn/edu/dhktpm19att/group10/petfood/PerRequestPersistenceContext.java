package vn.edu.dhktpm19att.group10.petfood;

import jakarta.persistence.EntityManager;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.setup.ConfigurableMockMvcBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * In a {@code @Transactional} test every MockMvc request joins the test's transaction, so they would share one
 * JPA persistence context. A real request has its own context, flushed at commit. This filter flushes and clears
 * the context after each request, so the next request sees rows the test changed with JDBC, and JDBC assertions
 * see what JPA wrote. The test transaction itself is still rolled back.
 */
@Component
class PerRequestPersistenceContext implements MockMvcBuilderCustomizer {
    private final EntityManager entityManager;

    PerRequestPersistenceContext(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void customize(ConfigurableMockMvcBuilder<?> builder) {
        builder.addFilters((request, response, chain) -> {
            try {
                chain.doFilter(request, response);
            } finally {
                if (TransactionSynchronizationManager.isActualTransactionActive()
                        && entityManager.isJoinedToTransaction()) {
                    entityManager.flush();
                    entityManager.clear();
                }
            }
        });
    }
}
