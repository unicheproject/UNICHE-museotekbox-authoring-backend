package com.museotek.box.domain.organisation;

/** An organisation that still has Boxes can't be deleted: they would keep logging in for an organisation that's gone. */
public class OrganisationHasBoxesException extends RuntimeException {
    public OrganisationHasBoxesException(String message) {
        super(message);
    }
}
