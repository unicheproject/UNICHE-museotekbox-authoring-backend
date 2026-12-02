package com.museotek.box.domain.scanobject;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import lombok.NoArgsConstructor;

@Entity
@DiscriminatorValue("COLOURED_CARD")
@NoArgsConstructor
public class ColouredCard extends ScanObject {
}
