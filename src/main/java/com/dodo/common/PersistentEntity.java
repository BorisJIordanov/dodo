package com.dodo.common;

import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.util.UUID;

/**
 * Base of every class that has its own table. The id exists from the start, so objects can be
 * compared before they are saved. The version stops two transactions from overwriting each other.
 */
@MappedSuperclass
public abstract class PersistentEntity {

    @Id
    private UUID id = UUID.randomUUID();

    @Version
    private Long version;

    public UUID id() {
        return id;
    }

    // Other objects are read through id(), because Hibernate may hand out proxies with empty fields.
    @Override
    public boolean equals(Object other) {
        return other instanceof PersistentEntity entity && id().equals(entity.id());
    }

    @Override
    public int hashCode() {
        return id().hashCode();
    }
}
