/**
 * The rules of the League's competitions that any sport's would share: the season's calendar, standings and the points
 * that order them, and cricket's table for now. The fixture list, promotion and relegation and the cup are two-sided,
 * so they're in {@code league.versus}. Everything here works on club ids and the shared {@code model.league} types, keeps its state in
 * immutable records, and draws only from a generator it's given. {@code docs/league.md} has the design.
 */
package org.merrihurst.subtletungsten.league.competition;
