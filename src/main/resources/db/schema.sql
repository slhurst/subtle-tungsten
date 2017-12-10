PRAGMA foreign_keys = ON;
CREATE TABLE IF NOT EXISTS team (
    id integer not null PRIMARY KEY,
	name varchar(255) not null UNIQUE
);

CREATE TABLE IF NOT EXISTS player (
    id integer not null PRIMARY KEY,
	name varchar(255) not null UNIQUE,
	batting_ability integer not null,
	bowling_ability integer not null
);

CREATE TABLE IF NOT EXISTS team_player (
	team_id integer,
	player_id integer,
 	FOREIGN KEY(team_id) REFERENCES team(id),
	FOREIGN KEY(player_id) REFERENCES player(id),
	PRIMARY KEY (team_id, player_id)
);

CREATE TABLE IF NOT EXISTS client (
	uuid varchar(36) not null PRIMARY KEY,
	endpoint varchar(1024) not null
);

CREATE TABLE IF NOT EXISTS match (
	id integer not null,
	client_id varchar(36) not null,
	home_team_name varchar(255) not null,
	away_team_name varchar(255) not null,
	FOREIGN KEY(client_id) REFERENCES client(uuid),
 	FOREIGN KEY(home_team_name) REFERENCES team(name),
 	FOREIGN KEY(away_team_name) REFERENCES team(name),
	PRIMARY KEY(id, client_id)
);

CREATE TABLE IF NOT EXISTS innings (
	id integer PRIMARY KEY,
	innings_of_match integer not null
		CHECK(innings_of_match >= 1 AND innings_of_match <=4),
	match_id integer not null,
	client_id varchar(36) not null,
	batting_team_name varchar(255) not null,
	runs integer not null DEFAULT 0,
	wickets integer not null DEFAULT 0,
	complete varchar(1) not null DEFAULT 'N'
		CHECK(complete in ('Y','N')),
	FOREIGN KEY(match_id, client_id) REFERENCES match(id,client_id),
	FOREIGN KEY(batting_team_name) REFERENCES team(name)
);

CREATE TABLE IF NOT EXISTS over (
	id integer PRIMARY KEY,
	innings_id integer not null,
	runs text,
	wickets text,
	FOREIGN KEY(id) REFERENCES innings(id)
);
