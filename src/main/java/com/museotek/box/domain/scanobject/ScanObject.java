package com.museotek.box.domain.scanobject;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "scan_objects")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "kind")
@Getter
@Setter
@NoArgsConstructor
public abstract class ScanObject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scan_object_type_id")
    private ScanObjectType scanObjectType;

    // What the object looks like, checked against its kind: the colour (RED) of a coloured card, the image URL of a
    // printed image, the model reference of a 3D object; empty for a draft. Not the card type above, which rules use.
    @Column(name = "type", length = 255)
    private String type;

    // Nullable: a Draft is digital-only and may have no physical tag assigned yet.
    @Column(name = "rfid_tag", unique = true, length = 255)
    private String rfidTag;

}
