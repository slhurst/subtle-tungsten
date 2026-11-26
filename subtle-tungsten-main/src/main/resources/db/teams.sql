INSERT INTO team (name) VALUES ('eng2016');
INSERT INTO team (name) VALUES ('sa2016');

INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('AN Cook',95,'LEFT',10,'RIGHT','FINGER_SPIN');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('AD Hales',70,'RIGHT',10,'RIGHT','MEDIUM');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('NRD Compton',80,'RIGHT',5,'RIGHT','FINGER_SPIN');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('JE Root',95,'RIGHT',40,'RIGHT','FINGER_SPIN');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('JWA Taylor',85,'RIGHT',5,'RIGHT','WRIST_SPIN');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('BA Stokes',85,'LEFT',70,'RIGHT','FAST_MEDIUM');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('JM Bairstow',85,'RIGHT',2,'RIGHT','MEDIUM');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('MM Ali',75,'LEFT',60,'RIGHT','FINGER_SPIN');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('CR Woakes',60,'RIGHT',70,'RIGHT','FAST_MEDIUM');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('SCJ Broad',45,'LEFT',90,'RIGHT','FAST_MEDIUM');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('ST Finn',10,'RIGHT',85,'RIGHT','FAST');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('S van Zyl',70,'LEFT',50,'RIGHT','MEDIUM');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('D Elgar',85,'LEFT',45,'LEFT','FINGER_SPIN');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('HM Amla',95,'RIGHT',10,'RIGHT','MEDIUM');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('AB de Villiers',98,'RIGHT',35,'RIGHT','MEDIUM');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('F du Plessis',80,'RIGHT',35,'RIGHT','WRIST_SPIN');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('T Bavuma',70,'RIGHT',10,'RIGHT','MEDIUM');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('JP Duminy',70,'LEFT',40,'RIGHT','FINGER_SPIN');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('KJ Abbott',40,'RIGHT',10,'RIGHT','FAST_MEDIUM');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('DW Steyn',35,'RIGHT',95,'RIGHT','FAST');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('DL Piedt',10,'RIGHT',75,'RIGHT','FINGER_SPIN');
INSERT INTO player (name,batting_ability,batting_hand,bowling_ability,bowling_arm,bowling_style) VALUES ('M Morkel',10,'LEFT',85,'RIGHT','FAST');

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
