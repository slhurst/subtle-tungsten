package org.merrihurst.subtletungsten.model.league;

/**
 * What sort of club it is. County and city clubs are permanent members of the world and held in the static data.
 * Amateur clubs are generated for each career and exist only to enter the cup.
 */
public enum ClubKind {
    COUNTY, CITY, AMATEUR
}
