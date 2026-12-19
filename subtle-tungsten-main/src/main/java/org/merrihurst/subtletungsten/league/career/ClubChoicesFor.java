package org.merrihurst.subtletungsten.league.career;

/**
 * Says whose decisions a club's are: the user's, the computer's, or the user's business with the computer's side.
 */
public interface ClubChoicesFor {

    ClubChoices of(int clubId);
}
