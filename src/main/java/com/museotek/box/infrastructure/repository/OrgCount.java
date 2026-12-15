package com.museotek.box.infrastructure.repository;

import java.util.UUID;

/** How many of something one organisation has, from a grouped count query. */
public interface OrgCount {
    UUID getOrgId();

    long getTotal();
}
