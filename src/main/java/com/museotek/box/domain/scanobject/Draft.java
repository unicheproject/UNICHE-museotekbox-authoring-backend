package com.museotek.box.domain.scanobject;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import lombok.NoArgsConstructor;

@Entity
@DiscriminatorValue("DRAFT")
@NoArgsConstructor
public class Draft extends ScanObject {
}
