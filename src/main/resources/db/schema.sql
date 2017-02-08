CREATE TABLE team (
	name varchar(255) not null PRIMARY KEY
);

CREATE TABLE player (
	name varchar(255) not null PRIMARY KEY,
	batting_ability integer not null,
	bowling_ability integer not null
);

CREATE TABLE team_player (
	team_name varchar2(255),
	player_name varchar2(255),
 	FOREIGN KEY(team_name) REFERENCES team(name),
	FOREIGN KEY(player_name) REFERENCES player(name),
	PRIMARY KEY (team_name, player_name)
);
	
