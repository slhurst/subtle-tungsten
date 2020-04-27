DROP TABLE team;
CREATE TABLE team (
	name varchar(255) not null PRIMARY KEY
);

DROP TABLE player;
CREATE TABLE player (
	name varchar(255) not null PRIMARY KEY,
	batting_ability integer not null,
	bowling_ability integer not null
);

DROP TABLE team_player;
CREATE TABLE team_player (
	team_name varchar2(255),
	player_name varchar2(255),
 	FOREIGN KEY(team_name) REFERENCES team(name),
	FOREIGN KEY(player_name) REFERENCES player(name),
	PRIMARY KEY (team_name, player_name)
);
	
