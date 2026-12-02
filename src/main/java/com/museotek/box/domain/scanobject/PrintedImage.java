package com.museotek.box.domain.scanobject;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import lombok.NoArgsConstructor;

@Entity
@DiscriminatorValue("PRINTED_IMAGE")
@NoArgsConstructor
public class PrintedImage extends ScanObject {
}
