package org.merrihurst.subtletungsten.model.league;

/**
 * What sort of club it is. County, city and town clubs are permanent members of the world and held in the static data;
 * a town club has only a women's side. Amateur clubs are generated for each career and exist only to enter the cup.
 */
public enum ClubKind {
    COUNTY, CITY, AMATEUR, TOWN
}
