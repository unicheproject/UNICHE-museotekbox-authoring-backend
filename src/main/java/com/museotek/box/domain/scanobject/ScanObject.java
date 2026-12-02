package com.museotek.box.domain.scanobject;

import com.museotek.box.domain.carddesign.CardKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "scan_objects")
@Getter
@Setter
@NoArgsConstructor
public class ScanObject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 31)
    private CardKind kind;

    // What the object looks like, checked against its kind: the colour (RED) of a coloured card, the image URL of a
    // printed image, the model reference of a 3D object, the action role (EXIT...); empty for a draft. Rules wait for a
    // kind and type, so every card with both matches.
    @Column(name = "type", length = 255)
    private String type;

    // Nullable: a draft is digital-only and may have no physical tag assigned yet.
    @Column(name = "rfid_tag", unique = true, length = 255)
    private String rfidTag;

}
