/**
 * The rules of the League's competitions: the season's calendar and fixtures, the table, promotion and relegation, and
 * the open cup. Everything here works on club ids and the shared {@code model.league} types, keeps its state in
 * immutable records, and draws only from a generator it's given. {@code docs/league.md} has the design.
 */
package org.merrihurst.subtletungsten.league.competition;
