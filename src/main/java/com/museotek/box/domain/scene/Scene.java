package com.museotek.box.domain.scene;

import com.museotek.box.domain.project.Project;
import com.museotek.box.domain.scanobject.CardRef;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "scenes")
@Getter
@Setter
@NoArgsConstructor
public class Scene {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(name = "scene_key", nullable = false, length = 64)
    private String sceneKey;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "position", nullable = false)
    private Integer position;

    @Column(name = "is_start", nullable = false)
    private boolean start;

    // The card that starts the experience (start scene only): any card of this kind and type.
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "kind", column = @Column(name = "start_card_kind")),
            @AttributeOverride(name = "type", column = @Column(name = "start_card_type"))
    })
    private CardRef startCard;
}
