package com.museotek.box.domain.scanobject;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import lombok.NoArgsConstructor;

@Entity
@DiscriminatorValue("THREE_D_PRINTED_OBJECT")
@NoArgsConstructor
public class ThreeDPrintedObject extends ScanObject {
}
