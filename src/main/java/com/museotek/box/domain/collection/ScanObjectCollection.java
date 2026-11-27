package com.museotek.box.domain.collection;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * An organisation's own named group of its cards ("collection"), so curators find the right cards faster while
 * building an experience. Only for organising: experiences, publishing and Boxes never read it. A card can be in
 * several collections. Deleting a collection keeps its cards; deleting a card takes it out of every collection
 * (the database does that, ON DELETE CASCADE).
 */
@Entity
@Table(name = "collections")
@Getter
@Setter
@NoArgsConstructor
public class ScanObjectCollection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    // Unique per organisation, ignoring case.
    @Column(name = "name", nullable = false, length = 255)
    private String name;

    // Only the ids: the cards themselves are fetched through the scan object list (?collectionId=).
    @ElementCollection
    @CollectionTable(name = "collection_scan_objects", joinColumns = @JoinColumn(name = "collection_id"))
    @Column(name = "scan_object_id", nullable = false)
    private Set<Long> scanObjectIds = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
