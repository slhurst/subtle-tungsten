DROP TABLE IF EXISTS team;
CREATE TABLE IF NOT EXISTS team (
	name varchar(255) not null PRIMARY KEY, -- the key the code looks teams up by
	display_name varchar(255) not null -- the name shown to people
);

DROP TABLE IF EXISTS player;
CREATE TABLE IF NOT EXISTS player (
	name varchar(255) not null PRIMARY KEY,
	batting_ability integer not null,
	batting_seam_ability integer not null, -- batting against seam movement
	batting_spin_ability integer not null, -- batting against spin
	batting_aggressive_ability integer not null,
	batting_defensive_ability integer not null,
	batting_hand varchar(5) not null CHECK (batting_hand IN ('LEFT', 'RIGHT')),
	-- running between the wickets; null means the same as batting_ability
	batting_running_ability integer CHECK (batting_running_ability BETWEEN 0 AND 100),
	-- favouring boundaries over rotating the strike; null means the same as batting_ability
	batting_power_ability integer CHECK (batting_power_ability BETWEEN 0 AND 100),
	-- batting against the short ball; null means the same as batting_ability
	batting_short_ball_ability integer CHECK (batting_short_ball_ability BETWEEN 0 AND 100),
	-- how little pressure tells on the batter; null means the same as batting_ability
	batting_composure integer CHECK (batting_composure BETWEEN 0 AND 100),
	bowling_ability integer not null,
	bowling_arm varchar(5) not null CHECK (bowling_arm IN ('LEFT', 'RIGHT')),
	bowling_style varchar(11) not null CHECK (bowling_style IN ('FAST', 'FAST_MEDIUM', 'MEDIUM_FAST', 'MEDIUM', 'FINGER_SPIN', 'WRIST_SPIN')),
	-- the bowler's usual speed; null means the typical speed for their style, as for part-timers nobody has timed
	bowling_speed_mph integer CHECK (bowling_speed_mph BETWEEN 30 AND 105),
	-- how consistently the bowler hits their line and length; null means the same as bowling_ability
	bowling_accuracy integer CHECK (bowling_accuracy BETWEEN 0 AND 100),
	-- how much the bowler swings and seams the ball, or turns it for a spinner; null means the same as bowling_ability
	bowling_movement integer CHECK (bowling_movement BETWEEN 0 AND 100),
	-- how slowly the bowler tires in a spell; null means the same as bowling_ability
	bowling_stamina integer CHECK (bowling_stamina BETWEEN 0 AND 100),
	-- how well the bowler bowls at the end of a limited-overs innings; null means the same as bowling_ability
	bowling_death integer CHECK (bowling_death BETWEEN 0 AND 100),
	wicketkeeper integer not null default 0,
	-- out of 100, where 70 is an average international fielder and 100 never drops a catch
	fielding_ability integer not null default 70 CHECK (fielding_ability BETWEEN 0 AND 100),
	-- on the same scale: how quickly the player gets to the ball and returns it
	fielding_speed integer not null default 70 CHECK (fielding_speed BETWEEN 0 AND 100),
	-- catching close to the bat, at slip, gully or short leg; null means the same as fielding_ability
	fielding_close_catching integer CHECK (fielding_close_catching BETWEEN 0 AND 100),
	-- the strength of the player's arm; null means the same as fielding_speed
	fielding_throwing integer CHECK (fielding_throwing BETWEEN 0 AND 100),
	-- on the same scale; only a wicketkeeper's counts, so anyone else's is left at 0
	keeping_ability integer not null default 0 CHECK (keeping_ability BETWEEN 0 AND 100)
);

DROP TABLE IF EXISTS team_player;
CREATE TABLE IF NOT EXISTS team_player (
	team_name varchar(255),
	player_name varchar(255),
	squad_position integer not null, -- the squad's batting order; a picked XI bats in this order
	default_xi integer not null default 0, -- picked when the side is chosen automatically
 	FOREIGN KEY(team_name) REFERENCES team(name),
	FOREIGN KEY(player_name) REFERENCES player(name),
	PRIMARY KEY (team_name, player_name)
);
	

-- The League's clubs. Ids are fixed in clubs.sql: a career refers to a club by id for years.
DROP TABLE IF EXISTS club;
CREATE TABLE IF NOT EXISTS club (
	id integer not null PRIMARY KEY,
	name varchar(255) not null UNIQUE,
	short_name varchar(20) not null,
	kind varchar(10) not null CHECK (kind IN ('COUNTY', 'CITY', 'TOWN')),
	region varchar(5) not null CHECK (region IN ('NORTH', 'SOUTH')),
	population integer not null,
	founded integer not null,
	colour varchar(7) not null,
	trim_colour varchar(7) not null,
	county_id integer, -- the county club a city club shares its catchment with; null for a county
	-- where the club's men's side plays in a career with no pre-history, or null for a club with only a women's side
	starting_division varchar(20) CHECK (starting_division IN ('ONE', 'TWO', 'THREE', 'FOUR', 'NATIONAL_NORTH', 'NATIONAL_SOUTH')),
	latitude real not null, -- degrees north, for telling which club is nearest the border between the regions
	FOREIGN KEY(county_id) REFERENCES club(id)
);

-- Which sides each club has (docs/womens-cricket.md). Every county and city club has its men's side, whose starting
-- division is the club's own; about forty have a women's side too, and the town clubs have only a women's side.
DROP TABLE IF EXISTS club_side;
CREATE TABLE IF NOT EXISTS club_side (
	club_id integer not null,
	category varchar(5) not null CHECK (category IN ('MEN', 'WOMEN')),
	founded integer not null,
	-- where a women's side plays in a career with no pre-history, or null for one that starts outside the pyramid;
	-- always null for a men's side, whose division is the club's
	starting_division varchar(20) CHECK (starting_division IN ('WOMEN_PREMIER', 'WOMEN_CHAMPIONSHIP', 'WOMEN_NORTH', 'WOMEN_SOUTH')),
	FOREIGN KEY(club_id) REFERENCES club(id),
	PRIMARY KEY (club_id, category),
	CHECK (category = 'WOMEN' OR starting_division IS NULL)
);

DROP TABLE IF EXISTS ground;
CREATE TABLE IF NOT EXISTS ground (
	-- the club that plays there, or 0 for the headquarters ground
	club_id integer not null PRIMARY KEY,
	name varchar(255) not null,
	floodlights integer not null,
	pavilion integer not null CHECK (pavilion BETWEEN 1 AND 5),
	hospitality_boxes integer not null,
	pitch_type varchar(20) not null CHECK (pitch_type IN ('BALANCED', 'GREEN_SEAMER', 'DUSTBOWL', 'ROAD')),
	-- where the rope is, in metres from the middle of the pitch: straight beyond either end, square of the pitch on
	-- average, and how much nearer it is square on one side than the other (Boundary.shaped)
	straight_metres integer not null CHECK (straight_metres BETWEEN 50 AND 90),
	square_metres integer not null CHECK (square_metres BETWEEN 50 AND 90),
	offset_metres integer not null CHECK (offset_metres BETWEEN 0 AND 12)
);

DROP TABLE IF EXISTS stand;
CREATE TABLE IF NOT EXISTS stand (
	club_id integer not null,
	position integer not null,
	name varchar(255) not null,
	capacity integer not null CHECK (capacity >= 0),
	FOREIGN KEY(club_id) REFERENCES ground(club_id),
	PRIMARY KEY (club_id, position)
);

DROP TABLE IF EXISTS rivalry;
CREATE TABLE IF NOT EXISTS rivalry (
	club_id integer not null,
	other_club_id integer not null,
	strength integer not null CHECK (strength BETWEEN 1 AND 10),
	CHECK (club_id < other_club_id), -- so a pair is only listed once
	FOREIGN KEY(club_id) REFERENCES club(id),
	FOREIGN KEY(other_club_id) REFERENCES club(id),
	PRIMARY KEY (club_id, other_club_id)
);
