CREATE TABLE team (
	id integer NOT NULL PRIMARY KEY AUTOINCREMENT,
	name varchar(255) not null
);

CREATE TABLE player (
	id integer NOT NULL PRIMARY KEY AUTOINCREMENT,
	name varchar(255) not null,
	batting_ability integer not null,
	bowling_ability integer not null
);

CREATE TABLE team_player (
	team_id integer,
	player_id integer,
 	FOREIGN KEY(team_id) REFERENCES team(id),
	FOREIGN KEY(player_id) REFERENCES player(id),
	PRIMARY KEY (team_id, player_id)
);
	
