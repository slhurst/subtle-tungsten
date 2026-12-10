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
	bowling_ability integer not null,
	bowling_arm varchar(5) not null CHECK (bowling_arm IN ('LEFT', 'RIGHT')),
	bowling_style varchar(11) not null CHECK (bowling_style IN ('FAST', 'FAST_MEDIUM', 'MEDIUM_FAST', 'MEDIUM', 'FINGER_SPIN', 'WRIST_SPIN')),
	-- the bowler's usual speed; null means the typical speed for their style, as for part-timers nobody has timed
	bowling_speed_mph integer CHECK (bowling_speed_mph BETWEEN 30 AND 105),
	-- how consistently the bowler hits their line and length; null means the same as bowling_ability
	bowling_accuracy integer CHECK (bowling_accuracy BETWEEN 0 AND 100),
	-- how much the bowler swings and seams the ball, or turns it for a spinner; null means the same as bowling_ability
	bowling_movement integer CHECK (bowling_movement BETWEEN 0 AND 100),
	wicketkeeper integer not null default 0,
	-- out of 100, where 70 is an average international fielder and 100 never drops a catch
	fielding_ability integer not null default 70 CHECK (fielding_ability BETWEEN 0 AND 100),
	-- on the same scale: how quickly the player gets to the ball and returns it
	fielding_speed integer not null default 70 CHECK (fielding_speed BETWEEN 0 AND 100),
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
	
