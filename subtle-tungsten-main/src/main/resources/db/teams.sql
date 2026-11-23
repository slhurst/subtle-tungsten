INSERT INTO team (name) VALUES ('eng2016');
INSERT INTO team (name) VALUES ('sa2016');

INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('AN Cook',95,10);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('AD Hales',70,10);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('NRD Compton',80,5);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('JE Root',95,40);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('JWA Taylor',85,5);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('BA Stokes',85,70);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('JM Bairstow',85,2);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('MM Ali',75,60);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('CR Woakes',60,70);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('SCJ Broad',45,90);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('ST Finn',10,85);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('S van Zyl',70,50);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('D Elgar',85,45);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('HM Amla',95,10);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('AB de Villiers',98,35);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('F du Plessis',80,35);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('T Bavuma',70,10);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('JP Duminy',70,40);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('KJ Abbott',40,10);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('DW Steyn',35,95);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('DL Piedt',10,75);
INSERT INTO player (name,batting_ability,bowling_ability) VALUES ('M Morkel',10,85);

INSERT INTO team_player VALUES
('eng2016','AN Cook'),
('eng2016','AD Hales'),
('eng2016','NRD Compton'),
('eng2016','JE Root'),
('eng2016','JWA Taylor'),
('eng2016','BA Stokes'),
('eng2016','JM Bairstow'),
('eng2016','MM Ali'),
('eng2016','CR Woakes'),
('eng2016','SCJ Broad'),
('eng2016','ST Finn');
INSERT INTO team_player VALUES
('sa2016','S van Zyl'),
('sa2016','D Elgar'),
('sa2016','HM Amla'),
('sa2016','AB de Villiers'),
('sa2016','F du Plessis'),
('sa2016','T Bavuma'),
('sa2016','JP Duminy'),
('sa2016','KJ Abbott'),
('sa2016','DW Steyn'),
('sa2016','DL Piedt'),
('sa2016','M Morkel');

UPDATE player SET wicketkeeper = 1 WHERE name IN ('JM Bairstow', 'AB de Villiers');
