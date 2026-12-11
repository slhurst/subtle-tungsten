package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Region;

import java.util.Map;

/**
 * How far north each club is, as the latitude of the place it is named for, which {@link PromotionRelegation} uses to
 * pick the club that crosses the border when the National League's regions are uneven. A club has no location in the
 * static data, so the names of the 70 clubs are looked up here.
 */
public final class Northing {

    private static final double NORTH_DEFAULT = 53.5;
    private static final double SOUTH_DEFAULT = 51.5;

    private static final Map<String, Double> LATITUDES = Map.ofEntries(
            Map.entry("Bedfordshire", 52.1), Map.entry("Berkshire", 51.45), Map.entry("Buckinghamshire", 51.8),
            Map.entry("Cambridgeshire", 52.3), Map.entry("Cheshire", 53.2), Map.entry("Cornwall", 50.4),
            Map.entry("Cumberland", 54.6), Map.entry("Derbyshire", 53.1), Map.entry("Devon", 50.8),
            Map.entry("Dorset", 50.8), Map.entry("Durham", 54.7), Map.entry("Essex", 51.8),
            Map.entry("Gloucestershire", 51.8), Map.entry("Hampshire", 51.0), Map.entry("Herefordshire", 52.1),
            Map.entry("Hertfordshire", 51.8), Map.entry("Huntingdonshire", 52.4), Map.entry("Kent", 51.2),
            Map.entry("Lancashire", 53.8), Map.entry("Leicestershire", 52.7), Map.entry("Lincolnshire", 53.1),
            Map.entry("Middlesex", 51.55), Map.entry("Norfolk", 52.7), Map.entry("Northamptonshire", 52.3),
            Map.entry("Northumberland", 55.2), Map.entry("Nottinghamshire", 53.0), Map.entry("Oxfordshire", 51.8),
            Map.entry("Rutland", 52.65), Map.entry("Shropshire", 52.6), Map.entry("Somerset", 51.1),
            Map.entry("Staffordshire", 52.9), Map.entry("Suffolk", 52.2), Map.entry("Surrey", 51.3),
            Map.entry("Sussex", 50.95), Map.entry("Warwickshire", 52.3), Map.entry("Westmorland", 54.5),
            Map.entry("Wiltshire", 51.3), Map.entry("Worcestershire", 52.2), Map.entry("Yorkshire", 54.0),
            Map.entry("Anglesey", 53.3), Map.entry("Brecknockshire", 51.95), Map.entry("Caernarfonshire", 53.0),
            Map.entry("Cardiganshire", 52.25), Map.entry("Carmarthenshire", 51.9), Map.entry("Denbighshire", 53.1),
            Map.entry("Flintshire", 53.2), Map.entry("Glamorgan", 51.6), Map.entry("Merionethshire", 52.8),
            Map.entry("Monmouthshire", 51.7), Map.entry("Montgomeryshire", 52.5), Map.entry("Pembrokeshire", 51.8),
            Map.entry("Radnorshire", 52.3), Map.entry("North London", 51.6), Map.entry("South London", 51.45),
            Map.entry("East London", 51.55), Map.entry("Birmingham", 52.5), Map.entry("Manchester", 53.5),
            Map.entry("Liverpool", 53.4), Map.entry("Leeds", 53.8), Map.entry("Sheffield", 53.4),
            Map.entry("Bristol", 51.45), Map.entry("Newcastle", 55.0), Map.entry("Bradford", 53.8),
            Map.entry("Nottingham", 52.95), Map.entry("Leicester", 52.6), Map.entry("Coventry", 52.4),
            Map.entry("Hull", 53.75), Map.entry("Stoke", 53.0), Map.entry("Plymouth", 50.4),
            Map.entry("Cardiff", 51.5));

    private Northing() {
    }

    /**
     * @return the club's latitude in degrees, or a typical one for its region if it isn't one of the 70
     */
    public static double of(Club club) {
        return LATITUDES.getOrDefault(club.name(), club.region() == Region.NORTH ? NORTH_DEFAULT : SOUTH_DEFAULT);
    }
}
