-- The League's clubs, their grounds and rivalries. A career refers to a club by its id for years, so an id never
-- changes and is never reused. Counties are 1 to 52 (England 1 to 39, then Wales 40 to 52), cities 53 to 70, and towns,
-- which have only a women's side, 71 to 77. Amateur clubs are generated for each career with ids from 1001. Every
-- name is geographic or invented.
--
-- North and South are divided by a line from the Wash to Cardigan Bay, along the southern borders of Lincolnshire,
-- Rutland, Leicestershire, Warwickshire, Worcestershire, Shropshire and Montgomeryshire.

INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (1,'Bedfordshire','Beds','COUNTY','SOUTH',700000,1868,'#1b4d8f','#f2c200',NULL,'FOUR',52.0);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (2,'Berkshire','Berks','COUNTY','SOUTH',920000,1870,'#006341','#ffffff',NULL,'FOUR',51.45);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (3,'Buckinghamshire','Bucks','COUNTY','SOUTH',850000,1866,'#7a1f3d','#e8b923',NULL,'THREE',51.8);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (4,'Cambridgeshire','Cambs','COUNTY','SOUTH',700000,1866,'#4a90c2','#12355b',NULL,'FOUR',52.35);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (5,'Cheshire','Cheshire','COUNTY','NORTH',1100000,1864,'#00563f','#e6b800',NULL,'THREE',53.2);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (6,'Cornwall','Cornwall','COUNTY','SOUTH',570000,1875,'#111111','#e9c500',NULL,'NATIONAL_SOUTH',50.4);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (7,'Cumberland','Cumberland','COUNTY','NORTH',420000,1872,'#3f6f2a','#ffffff',NULL,'NATIONAL_NORTH',54.65);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (8,'Derbyshire','Derbys','COUNTY','NORTH',1060000,1851,'#0a2d5e','#c9a227',NULL,'THREE',53.05);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (9,'Devon','Devon','COUNTY','SOUTH',1200000,1869,'#005a43','#c8102e',NULL,'THREE',50.75);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (10,'Dorset','Dorset','COUNTY','SOUTH',780000,1873,'#00704a','#f4d35e',NULL,'NATIONAL_SOUTH',50.75);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (11,'Durham','Durham','COUNTY','NORTH',1500000,1854,'#6e1e3a','#f1b82d',NULL,'TWO',54.7);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (12,'Essex','Essex','COUNTY','SOUTH',3200000,1849,'#10264f','#d4a017',NULL,'ONE',51.75);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (13,'Gloucestershire','Glos','COUNTY','SOUTH',1550000,1848,'#5a2a1e','#e0a526',NULL,'TWO',51.85);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (14,'Hampshire','Hants','COUNTY','SOUTH',1900000,1850,'#14213d','#fca311',NULL,'ONE',51.05);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (15,'Herefordshire','Hereford','COUNTY','SOUTH',190000,1867,'#7b2d26','#d9d9d9',NULL,'NATIONAL_SOUTH',52.1);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (16,'Hertfordshire','Herts','COUNTY','SOUTH',1250000,1855,'#1f3a93','#f5f5f5',NULL,'THREE',51.8);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (17,'Huntingdonshire','Hunts','COUNTY','SOUTH',200000,1869,'#8c1c13','#f0c808',NULL,'NATIONAL_SOUTH',52.35);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (18,'Kent','Kent','COUNTY','SOUTH',2300000,1842,'#7c0a02','#ffffff',NULL,'ONE',51.2);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (19,'Lancashire','Lancs','COUNTY','NORTH',4900000,1846,'#c8102e','#0b2545',NULL,'ONE',53.8);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (20,'Leicestershire','Leics','COUNTY','NORTH',1100000,1858,'#005f36','#c8102e',NULL,'TWO',52.65);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (21,'Lincolnshire','Lincs','COUNTY','NORTH',1100000,1861,'#005a8d','#f2f2f2',NULL,'FOUR',53.1);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (22,'Middlesex','Middx','COUNTY','SOUTH',4300000,1844,'#0b1f66','#d11141',NULL,'ONE',51.55);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (23,'Norfolk','Norfolk','COUNTY','SOUTH',920000,1856,'#2f6b3a','#ffd447',NULL,'FOUR',52.65);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (24,'Northamptonshire','Northants','COUNTY','SOUTH',830000,1860,'#7a0019','#e5b53b',NULL,'TWO',52.3);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (25,'Northumberland','Northumb','COUNTY','NORTH',1450000,1862,'#8b0000','#f6c700',NULL,'THREE',55.2);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (26,'Nottinghamshire','Notts','COUNTY','NORTH',1170000,1841,'#1a5632','#e8c547',NULL,'ONE',53.1);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (27,'Oxfordshire','Oxon','COUNTY','SOUTH',720000,1859,'#002147','#9dc3e6',NULL,'FOUR',51.75);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (28,'Rutland','Rutland','COUNTY','NORTH',42000,1874,'#2e8b57','#fff44f',NULL,'NATIONAL_NORTH',52.65);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (29,'Shropshire','Shrops','COUNTY','NORTH',510000,1865,'#003c71','#f7a823',NULL,'NATIONAL_NORTH',52.7);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (30,'Somerset','Somerset','COUNTY','SOUTH',1000000,1857,'#5b0f1b','#c0c0c0',NULL,'TWO',51.1);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (31,'Staffordshire','Staffs','COUNTY','NORTH',2000000,1863,'#1c1c1c','#d62828',NULL,'THREE',52.85);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (32,'Suffolk','Suffolk','COUNTY','SOUTH',760000,1864,'#8b6508','#1d3557',NULL,'FOUR',52.2);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (33,'Surrey','Surrey','COUNTY','SOUTH',3800000,1840,'#5c4033','#c19a6b',NULL,'ONE',51.3);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (34,'Sussex','Sussex','COUNTY','SOUTH',1750000,1839,'#00205b','#6cace4',NULL,'ONE',50.95);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (35,'Warwickshire','Warks','COUNTY','NORTH',2400000,1852,'#003087','#ffb81c',NULL,'ONE',52.3);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (36,'Westmorland','Westm','COUNTY','NORTH',90000,1876,'#4b6043','#e9e4d0',NULL,'NATIONAL_NORTH',54.45);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (37,'Wiltshire','Wilts','COUNTY','SOUTH',730000,1867,'#355e3b','#d4af37',NULL,'NATIONAL_SOUTH',51.3);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (38,'Worcestershire','Worcs','COUNTY','NORTH',870000,1853,'#004225','#0f0f0f',NULL,'TWO',52.2);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (39,'Yorkshire','Yorks','COUNTY','NORTH',5400000,1843,'#0033a0','#ffd100',NULL,'ONE',54.0);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (40,'Anglesey','Anglesey','COUNTY','NORTH',70000,1884,'#b22222','#2e8b57',NULL,'NATIONAL_NORTH',53.3);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (41,'Brecknockshire','Brecon','COUNTY','SOUTH',45000,1882,'#386641','#f2e8cf',NULL,'NATIONAL_SOUTH',51.95);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (42,'Caernarfonshire','Caerns','COUNTY','NORTH',130000,1881,'#23395d','#d1495b',NULL,'NATIONAL_NORTH',53.0);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (43,'Cardiganshire','Cardigan','COUNTY','SOUTH',72000,1885,'#006d77','#edf6f9',NULL,'NATIONAL_SOUTH',52.25);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (44,'Carmarthenshire','Carms','COUNTY','SOUTH',190000,1878,'#9d0208','#ffba08',NULL,'NATIONAL_SOUTH',51.9);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (45,'Denbighshire','Denbigh','COUNTY','NORTH',250000,1879,'#264653','#e9c46a',NULL,'NATIONAL_NORTH',53.1);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (46,'Flintshire','Flint','COUNTY','NORTH',210000,1880,'#6a040f','#dee2e6',NULL,'NATIONAL_NORTH',53.2);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (47,'Glamorgan','Glam','COUNTY','SOUTH',1300000,1869,'#002855','#ffd700',NULL,'TWO',51.6);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (48,'Merionethshire','Merioneth','COUNTY','NORTH',40000,1886,'#4a5759','#b0c4b1',NULL,'NATIONAL_NORTH',52.8);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (49,'Monmouthshire','Monmouth','COUNTY','SOUTH',450000,1874,'#800020','#f5deb3',NULL,'FOUR',51.7);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (50,'Montgomeryshire','Montgom','COUNTY','NORTH',65000,1883,'#588157','#dad7cd',NULL,'NATIONAL_NORTH',52.55);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (51,'Pembrokeshire','Pembs','COUNTY','SOUTH',125000,1877,'#0077b6','#ffffff',NULL,'NATIONAL_SOUTH',51.8);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (52,'Radnorshire','Radnor','COUNTY','SOUTH',26000,1887,'#bc4749','#f2e8cf',NULL,'NATIONAL_SOUTH',52.3);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (53,'North London','N London','CITY','SOUTH',2600000,1894,'#d00000','#ffffff',22,'TWO',51.6);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (54,'South London','S London','CITY','SOUTH',2800000,1896,'#6a0dad','#ffd60a',33,'THREE',51.45);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (55,'East London','E London','CITY','SOUTH',2400000,1898,'#006d5b','#ff7f11',12,'THREE',51.55);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (56,'Birmingham','Birm','CITY','NORTH',1150000,1891,'#4b0082','#f4a261',35,'ONE',52.48);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (57,'Manchester','Manch','CITY','NORTH',1500000,1890,'#9b111e','#ffd166',19,'ONE',53.48);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (58,'Liverpool','L''pool','CITY','NORTH',900000,1892,'#c1121f','#fdf0d5',19,'TWO',53.41);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (59,'Leeds','Leeds','CITY','NORTH',810000,1899,'#ffffff','#1d428a',39,'TWO',53.8);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (60,'Sheffield','Sheff','CITY','NORTH',690000,1893,'#d62828','#111111',39,'THREE',53.38);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (61,'Bristol','Bristol','CITY','SOUTH',720000,1901,'#e63946','#1d3557',13,'THREE',51.45);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (62,'Newcastle','Newcastle','CITY','NORTH',830000,1895,'#000000','#ffffff',25,'THREE',54.98);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (63,'Bradford','Bradford','CITY','NORTH',550000,1903,'#8d0801','#f4d58d',39,'FOUR',53.79);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (64,'Nottingham','Nottm','CITY','NORTH',640000,1912,'#ce1126','#f5f5f5',26,'TWO',52.95);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (65,'Leicester','Leic','CITY','NORTH',560000,1920,'#0057b8','#fdbe11',20,'FOUR',52.64);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (66,'Coventry','Coventry','CITY','NORTH',390000,1928,'#6cabdd','#1c2c5b',35,'FOUR',52.41);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (67,'Hull','Hull','CITY','NORTH',420000,1925,'#f5a12d','#000000',39,'FOUR',53.74);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (68,'Stoke','Stoke','CITY','NORTH',380000,1922,'#e03a3e','#1b449c',31,'NATIONAL_NORTH',53.0);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (69,'Plymouth','Plymouth','CITY','SOUTH',310000,1930,'#00493b','#d4d4d4',9,'NATIONAL_SOUTH',50.37);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (70,'Cardiff','Cardiff','CITY','SOUTH',480000,1905,'#0070b5','#d11524',47,'TWO',51.48);

INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (1,'Ouse Meadow',0,2,1,'BALANCED',68,68,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (1,1,'Members Stand',1900),(1,2,'Church End',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (2,'Kennet Park',0,2,1,'BALANCED',71,67,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (2,1,'Committee Stand',2000),(2,2,'Railway End',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (3,'Chiltern View',0,3,3,'GREEN_SEAMER',75,67,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (3,1,'Long Room Stand',2250),(3,2,'Market End',1850),(3,3,'Poplar Terrace',1500);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (4,'Fenside',0,2,1,'ROAD',65,67,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (4,1,'Pavilion Stand',1900),(4,2,'River End',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (5,'Dee Meadows',0,3,3,'GREEN_SEAMER',71,69,4);
INSERT INTO stand (club_id,position,name,capacity) VALUES (5,1,'Members Stand',2350),(5,2,'Church End',1950),(5,3,'South Terrace',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (6,'Tamar Field',0,1,0,'GREEN_SEAMER',67,61,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (6,1,'Committee Stand',950),(6,2,'Railway End',650);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (7,'Eden Holme',0,1,0,'GREEN_SEAMER',64,68,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (7,1,'Long Room Stand',950),(7,2,'Market End',650);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (8,'Derwent Park',0,3,3,'GREEN_SEAMER',70,70,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (8,1,'Pavilion Stand',2350),(8,2,'River End',1950),(8,3,'North Terrace',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (9,'Exe Meadow',0,3,3,'BALANCED',70,66,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (9,1,'Members Stand',2400),(9,2,'Church End',2000),(9,3,'South Terrace',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (10,'Stour Field',0,1,0,'BALANCED',69,61,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (10,1,'Committee Stand',1000),(10,2,'Railway End',700);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (11,'Wearside',1,3,6,'GREEN_SEAMER',71,73,4);
INSERT INTO stand (club_id,position,name,capacity) VALUES (11,1,'Long Room Stand',3500),(11,2,'Market End',2500),(11,3,'Poplar Terrace',2200),(11,4,'Hill Stand',1800);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (12,'Chelmer Park',1,4,12,'DUSTBOWL',71,69,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (12,1,'Pavilion Stand',6000),(12,2,'River End',5600),(12,3,'North Terrace',4400),(12,4,'East Stand',4000);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (13,'Severn Lawns',1,3,6,'BALANCED',75,69,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (13,1,'Members Stand',3550),(13,2,'Church End',2500),(13,3,'South Terrace',2200),(13,4,'Orchard Side',1800);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (14,'Itchen Park',1,4,12,'BALANCED',72,76,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (14,1,'Committee Stand',5050),(14,2,'Railway End',4700),(14,3,'Mill Side',3700),(14,4,'West Bank',3350);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (15,'Wye Pasture',0,1,0,'GREEN_SEAMER',64,64,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (15,1,'Long Room Stand',900),(15,2,'Market End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (16,'Beane Park',0,3,3,'ROAD',70,66,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (16,1,'Pavilion Stand',2400),(16,2,'River End',2000),(16,3,'North Terrace',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (17,'Nene Field',0,1,0,'DUSTBOWL',67,59,4);
INSERT INTO stand (club_id,position,name,capacity) VALUES (17,1,'Members Stand',900),(17,2,'Church End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (18,'Medway Park',1,4,12,'BALANCED',71,73,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (18,1,'Committee Stand',5350),(18,2,'Railway End',5000),(18,3,'Mill Side',3900),(18,4,'West Bank',3550);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (19,'Rose Park',1,5,12,'GREEN_SEAMER',76,74,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (19,1,'Long Room Stand',6050),(19,2,'Market End',5650),(19,3,'Poplar Terrace',4450),(19,4,'Hill Stand',4050);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (20,'Soar Meadow',1,3,6,'DUSTBOWL',72,66,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (20,1,'Pavilion Stand',3250),(20,2,'River End',2300),(20,3,'North Terrace',2050),(20,4,'East Stand',1650);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (21,'Witham Common',0,2,1,'ROAD',66,70,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (21,1,'Members Stand',2050),(21,2,'Church End',1650);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (22,'Brent Fields',1,5,12,'ROAD',73,73,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (22,1,'Committee Stand',6050),(22,2,'Railway End',5650),(22,3,'Mill Side',4450),(22,4,'West Bank',4050);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (23,'Wensum Park',0,2,1,'ROAD',69,65,4);
INSERT INTO stand (club_id,position,name,capacity) VALUES (23,1,'Long Room Stand',2000),(23,2,'Market End',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (24,'Wellbrook',1,3,6,'DUSTBOWL',72,64,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (24,1,'Pavilion Stand',3100),(24,2,'River End',2200),(24,3,'North Terrace',1950),(24,4,'East Stand',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (25,'Coquet Field',0,3,3,'GREEN_SEAMER',67,69,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (25,1,'Members Stand',2500),(25,2,'Church End',2050),(25,3,'South Terrace',1650);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (26,'Meadowbank',1,4,12,'BALANCED',73,71,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (26,1,'Committee Stand',4450),(26,2,'Railway End',4150),(26,3,'Mill Side',3300),(26,4,'West Bank',3000);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (27,'Cherwell Meadow',0,2,1,'BALANCED',71,65,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (27,1,'Long Room Stand',1900),(27,2,'Market End',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (28,'Chater Green',0,1,0,'ROAD',58,62,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (28,1,'Pavilion Stand',900),(28,2,'River End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (29,'Wrekin Field',0,1,0,'BALANCED',66,66,4);
INSERT INTO stand (club_id,position,name,capacity) VALUES (29,1,'Members Stand',950),(29,2,'Church End',650);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (30,'Parrett Park',1,3,6,'ROAD',67,63,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (30,1,'Committee Stand',3200),(30,2,'Railway End',2300),(30,3,'Mill Side',2000),(30,4,'West Bank',1650);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (31,'Trentside',0,3,3,'BALANCED',74,66,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (31,1,'Long Room Stand',2700),(31,2,'Market End',2250),(31,3,'Poplar Terrace',1850);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (32,'Orwell Park',0,2,1,'BALANCED',66,68,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (32,1,'Pavilion Stand',1900),(32,2,'River End',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (33,'Wandle Park',1,5,12,'ROAD',77,75,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (33,1,'Members Stand',6050),(33,2,'Church End',5650),(33,3,'South Terrace',4450),(33,4,'Orchard Side',4050);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (34,'Downs View',1,4,12,'GREEN_SEAMER',74,68,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (34,1,'Committee Stand',4900),(34,2,'Railway End',4600),(34,3,'Mill Side',3600),(34,4,'West Bank',3300);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (35,'Avon Park',1,4,12,'BALANCED',72,76,4);
INSERT INTO stand (club_id,position,name,capacity) VALUES (35,1,'Long Room Stand',5400),(35,2,'Market End',5050),(35,3,'Poplar Terrace',3950),(35,4,'Hill Stand',3600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (36,'Kent Holme',0,1,0,'GREEN_SEAMER',62,62,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (36,1,'Pavilion Stand',900),(36,2,'River End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (37,'Kingsbury Down',0,1,0,'DUSTBOWL',69,65,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (37,1,'Members Stand',1000),(37,2,'Church End',700);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (38,'Teme Meadow',1,3,6,'BALANCED',72,64,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (38,1,'Committee Stand',3150),(38,2,'Railway End',2250),(38,3,'Mill Side',2000),(38,4,'West Bank',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (39,'Ridings Park',1,5,12,'GREEN_SEAMER',74,76,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (39,1,'Long Room Stand',6050),(39,2,'Market End',5650),(39,3,'Poplar Terrace',4450),(39,4,'Hill Stand',4050);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (40,'Menai Field',0,1,0,'GREEN_SEAMER',63,61,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (40,1,'Pavilion Stand',900),(40,2,'River End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (41,'Usk Dingle',0,1,0,'BALANCED',65,59,4);
INSERT INTO stand (club_id,position,name,capacity) VALUES (41,1,'Members Stand',900),(41,2,'Church End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (42,'Seiont Park',0,1,0,'GREEN_SEAMER',62,66,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (42,1,'Committee Stand',900),(42,2,'Railway End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (43,'Teifi Flats',0,1,0,'BALANCED',62,62,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (43,1,'Long Room Stand',900),(43,2,'Market End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (44,'Towy Park',0,1,0,'BALANCED',67,63,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (44,1,'Pavilion Stand',900),(44,2,'River End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (45,'Clwyd Vale',0,1,0,'BALANCED',69,61,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (45,1,'Members Stand',900),(45,2,'Church End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (46,'Alyn Park',0,1,0,'ROAD',65,67,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (46,1,'Committee Stand',900),(46,2,'Railway End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (47,'Taff Meadow',1,3,6,'BALANCED',71,69,4);
INSERT INTO stand (club_id,position,name,capacity) VALUES (47,1,'Long Room Stand',3400),(47,2,'Market End',2400),(47,3,'Poplar Terrace',2150),(47,4,'Hill Stand',1750);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (48,'Mawddach Field',0,1,0,'GREEN_SEAMER',64,58,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (48,1,'Pavilion Stand',900),(48,2,'River End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (49,'Ebbw Park',0,2,1,'DUSTBOWL',64,68,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (49,1,'Members Stand',1800),(49,2,'Church End',1500);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (50,'Vyrnwy Field',0,1,0,'GREEN_SEAMER',62,62,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (50,1,'Committee Stand',900),(50,2,'Railway End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (51,'Cleddau Park',0,1,0,'GREEN_SEAMER',65,61,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (51,1,'Long Room Stand',900),(51,2,'Market End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (52,'Ithon Field',0,1,0,'BALANCED',64,56,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (52,1,'Pavilion Stand',850),(52,2,'River End',550);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (53,'Highfield Park',1,3,6,'ROAD',70,72,4);
INSERT INTO stand (club_id,position,name,capacity) VALUES (53,1,'Members Stand',4100),(53,2,'Church End',2900),(53,3,'South Terrace',2550),(53,4,'Orchard Side',2100);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (54,'Effra Park',0,3,3,'DUSTBOWL',71,69,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (54,1,'Committee Stand',3050),(54,2,'Railway End',2500),(54,3,'Mill Side',2050);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (55,'Lea Bank',0,3,3,'BALANCED',71,65,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (55,1,'Long Room Stand',2900),(55,2,'Market End',2400),(55,3,'Poplar Terrace',1950);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (56,'Rea Park',1,4,12,'ROAD',71,75,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (56,1,'Pavilion Stand',4450),(56,2,'River End',4150),(56,3,'North Terrace',3300),(56,4,'East Stand',3000);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (57,'Irwell Park',1,4,12,'BALANCED',72,72,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (57,1,'Members Stand',4750),(57,2,'Church End',4400),(57,3,'South Terrace',3500),(57,4,'Orchard Side',3150);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (58,'Mersey Side Lawns',1,3,6,'GREEN_SEAMER',72,68,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (58,1,'Committee Stand',3150),(58,2,'Railway End',2250),(58,3,'Mill Side',2000),(58,4,'West Bank',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (59,'Aire Park',1,3,6,'BALANCED',75,67,4);
INSERT INTO stand (club_id,position,name,capacity) VALUES (59,1,'Long Room Stand',3100),(59,2,'Market End',2200),(59,3,'Poplar Terrace',1950),(59,4,'Hill Stand',1600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (60,'Porter Brook',0,3,3,'BALANCED',67,69,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (60,1,'Pavilion Stand',2200),(60,2,'River End',1800),(60,3,'North Terrace',1500);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (61,'Frome Park',0,3,3,'BALANCED',69,67,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (61,1,'Members Stand',2200),(61,2,'Church End',1800),(61,3,'South Terrace',1500);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (62,'Ouseburn Park',0,3,3,'GREEN_SEAMER',72,66,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (62,1,'Committee Stand',2250),(62,2,'Railway End',1850),(62,3,'Mill Side',1500);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (63,'Beckside',0,2,1,'DUSTBOWL',64,68,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (63,1,'Long Room Stand',1850),(63,2,'Market End',1550);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (64,'Leen Park',1,3,6,'ROAD',66,66,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (64,1,'Pavilion Stand',3000),(64,2,'River End',2150),(64,3,'North Terrace',1900),(64,4,'East Stand',1550);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (65,'Abbey Water',0,2,1,'DUSTBOWL',67,63,4);
INSERT INTO stand (club_id,position,name,capacity) VALUES (65,1,'Members Stand',1850),(65,2,'Church End',1550);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (66,'Sherbourne Park',0,2,1,'BALANCED',69,61,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (66,1,'Committee Stand',1800),(66,2,'Railway End',1500);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (67,'Humber Gate',0,2,1,'ROAD',65,67,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (67,1,'Long Room Stand',1800),(67,2,'Market End',1500);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (68,'Kiln Park',0,1,0,'BALANCED',66,64,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (68,1,'Pavilion Stand',950),(68,2,'River End',650);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (69,'Plym Haven',0,1,0,'GREEN_SEAMER',67,61,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (69,1,'Members Stand',900),(69,2,'Church End',600);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (70,'Roath Fields',1,3,6,'BALANCED',65,69,6);
INSERT INTO stand (club_id,position,name,capacity) VALUES (70,1,'Committee Stand',2950),(70,2,'Railway End',2100),(70,3,'Mill Side',1850),(70,4,'West Bank',1500);
-- Club id 0 is the headquarters ground, which no club owns: the cup final is played there.
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (0,'League Headquarters',1,5,30,'BALANCED',73,77,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (0,1,'Pavilion Stand',8400),(0,2,'River End',7850),(0,3,'North Terrace',6150),(0,4,'East Stand',5600);

-- The town clubs, which have only a women's side (docs/womens-cricket.md): towns with no club of their own and a
-- history in the women's game, each sharing its catchment with the county it's in.
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (71,'Loughborough','Lboro','TOWN','NORTH',60000,1921,'#5b2c83','#f3c623',20,NULL,52.77);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (72,'Reading','Reading','TOWN','SOUTH',175000,1890,'#00205b','#e4002b',2,NULL,51.45);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (73,'Cheltenham','Chelt','TOWN','SOUTH',120000,1926,'#7d1d3f','#d9c48a',13,NULL,51.9);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (74,'Southampton','Soton','TOWN','SOUTH',250000,1924,'#d71920','#1b1b1b',14,NULL,50.91);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (75,'York','York','TOWN','NORTH',210000,1887,'#6f263d','#c9b037',39,NULL,53.96);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (76,'Guildford','Guildford','TOWN','SOUTH',80000,1912,'#0f6e3f','#f2f2f2',33,NULL,51.24);
INSERT INTO club (id,name,short_name,kind,region,population,founded,colour,trim_colour,county_id,starting_division,latitude) VALUES (77,'Exeter','Exeter','TOWN','SOUTH',130000,1923,'#b5121b','#111111',9,NULL,50.72);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (71,'Charnwood Road',0,2,1,'BALANCED',64,66,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (71,1,'Pavilion Stand',1300),(71,2,'College End',1100);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (72,'Abbey Meadows',1,2,2,'BALANCED',66,65,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (72,1,'Abbey Stand',1500),(72,2,'Kennet End',1200),(72,3,'Forbury Bank',900);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (73,'College Lawn',0,2,1,'DUSTBOWL',64,63,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (73,1,'Festival Stand',1300),(73,2,'Promenade End',1000);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (74,'Itchen Park',0,2,1,'BALANCED',65,67,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (74,1,'Docks Stand',1500),(74,2,'Common End',1200);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (75,'Knavesmire Lane',0,2,1,'GREEN_SEAMER',66,64,3);
INSERT INTO stand (club_id,position,name,capacity) VALUES (75,1,'Minster Stand',1400),(75,2,'Ouse End',1100);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (76,'Wey Meadows',0,2,1,'BALANCED',63,65,2);
INSERT INTO stand (club_id,position,name,capacity) VALUES (76,1,'Downs Stand',1100),(76,2,'Wey End',900);
INSERT INTO ground (club_id,name,floodlights,pavilion,hospitality_boxes,pitch_type,straight_metres,square_metres,offset_metres) VALUES (77,'Exe Fields',0,1,0,'BALANCED',62,64,0);
INSERT INTO stand (club_id,position,name,capacity) VALUES (77,1,'Cathedral Stand',1000),(77,2,'Quay End',800);

-- Every county and city club's men's side, founded with the club, and the women's sides. A women's side with no
-- starting division starts outside the pyramid, in the Women's Cup.
INSERT INTO club_side (club_id,category,founded,starting_division) VALUES
(1,'MEN',1868,NULL),
(2,'MEN',1870,NULL),
(3,'MEN',1866,NULL),
(4,'MEN',1866,NULL),
(5,'MEN',1864,NULL),
(6,'MEN',1875,NULL),
(7,'MEN',1872,NULL),
(8,'MEN',1851,NULL),
(9,'MEN',1869,NULL),
(10,'MEN',1873,NULL),
(11,'MEN',1854,NULL),
(12,'MEN',1849,NULL),
(13,'MEN',1848,NULL),
(14,'MEN',1850,NULL),
(15,'MEN',1867,NULL),
(16,'MEN',1855,NULL),
(17,'MEN',1869,NULL),
(18,'MEN',1842,NULL),
(19,'MEN',1846,NULL),
(20,'MEN',1858,NULL),
(21,'MEN',1861,NULL),
(22,'MEN',1844,NULL),
(23,'MEN',1856,NULL),
(24,'MEN',1860,NULL),
(25,'MEN',1862,NULL),
(26,'MEN',1841,NULL),
(27,'MEN',1859,NULL),
(28,'MEN',1874,NULL),
(29,'MEN',1865,NULL),
(30,'MEN',1857,NULL),
(31,'MEN',1863,NULL),
(32,'MEN',1864,NULL),
(33,'MEN',1840,NULL),
(34,'MEN',1839,NULL),
(35,'MEN',1852,NULL),
(36,'MEN',1876,NULL),
(37,'MEN',1867,NULL),
(38,'MEN',1853,NULL),
(39,'MEN',1843,NULL),
(40,'MEN',1884,NULL),
(41,'MEN',1882,NULL),
(42,'MEN',1881,NULL),
(43,'MEN',1885,NULL),
(44,'MEN',1878,NULL),
(45,'MEN',1879,NULL),
(46,'MEN',1880,NULL),
(47,'MEN',1869,NULL),
(48,'MEN',1886,NULL),
(49,'MEN',1874,NULL),
(50,'MEN',1883,NULL),
(51,'MEN',1877,NULL),
(52,'MEN',1887,NULL),
(53,'MEN',1894,NULL),
(54,'MEN',1896,NULL),
(55,'MEN',1898,NULL),
(56,'MEN',1891,NULL),
(57,'MEN',1890,NULL),
(58,'MEN',1892,NULL),
(59,'MEN',1899,NULL),
(60,'MEN',1893,NULL),
(61,'MEN',1901,NULL),
(62,'MEN',1895,NULL),
(63,'MEN',1903,NULL),
(64,'MEN',1912,NULL),
(65,'MEN',1920,NULL),
(66,'MEN',1928,NULL),
(67,'MEN',1925,NULL),
(68,'MEN',1922,NULL),
(69,'MEN',1930,NULL),
(70,'MEN',1905,NULL),
(39,'WOMEN',1918,'WOMEN_PREMIER'),
(19,'WOMEN',1903,'WOMEN_PREMIER'),
(22,'WOMEN',1899,'WOMEN_PREMIER'),
(33,'WOMEN',1901,'WOMEN_PREMIER'),
(18,'WOMEN',1896,'WOMEN_PREMIER'),
(35,'WOMEN',1915,'WOMEN_PREMIER'),
(34,'WOMEN',1908,'WOMEN_PREMIER'),
(26,'WOMEN',1902,'WOMEN_PREMIER'),
(12,'WOMEN',1904,'WOMEN_PREMIER'),
(14,'WOMEN',1918,'WOMEN_PREMIER'),
(57,'WOMEN',1944,'WOMEN_CHAMPIONSHIP'),
(56,'WOMEN',1938,'WOMEN_CHAMPIONSHIP'),
(30,'WOMEN',1905,'WOMEN_CHAMPIONSHIP'),
(11,'WOMEN',1897,'WOMEN_CHAMPIONSHIP'),
(13,'WOMEN',1911,'WOMEN_CHAMPIONSHIP'),
(53,'WOMEN',1945,'WOMEN_CHAMPIONSHIP'),
(20,'WOMEN',1910,'WOMEN_CHAMPIONSHIP'),
(38,'WOMEN',1911,'WOMEN_CHAMPIONSHIP'),
(72,'WOMEN',1890,'WOMEN_CHAMPIONSHIP'),
(71,'WOMEN',1921,'WOMEN_CHAMPIONSHIP'),
(59,'WOMEN',1942,'WOMEN_NORTH'),
(64,'WOMEN',1952,'WOMEN_NORTH'),
(31,'WOMEN',1912,'WOMEN_NORTH'),
(25,'WOMEN',1895,'WOMEN_NORTH'),
(5,'WOMEN',1905,'WOMEN_NORTH'),
(8,'WOMEN',1901,'WOMEN_NORTH'),
(60,'WOMEN',1943,'WOMEN_NORTH'),
(62,'WOMEN',1934,'WOMEN_NORTH'),
(58,'WOMEN',1928,'WOMEN_NORTH'),
(75,'WOMEN',1887,'WOMEN_NORTH'),
(47,'WOMEN',1903,'WOMEN_SOUTH'),
(24,'WOMEN',1913,'WOMEN_SOUTH'),
(70,'WOMEN',1950,'WOMEN_SOUTH'),
(54,'WOMEN',1929,'WOMEN_SOUTH'),
(55,'WOMEN',1938,'WOMEN_SOUTH'),
(16,'WOMEN',1907,'WOMEN_SOUTH'),
(9,'WOMEN',1912,'WOMEN_SOUTH'),
(61,'WOMEN',1933,'WOMEN_SOUTH'),
(74,'WOMEN',1924,'WOMEN_SOUTH'),
(76,'WOMEN',1912,'WOMEN_SOUTH'),
(3,'WOMEN',1917,NULL),
(2,'WOMEN',1914,NULL),
(23,'WOMEN',1906,NULL),
(21,'WOMEN',1917,NULL),
(77,'WOMEN',1923,NULL),
(4,'WOMEN',1899,NULL),
(27,'WOMEN',1909,NULL),
(73,'WOMEN',1926,NULL);

INSERT INTO rivalry (club_id,other_club_id,strength) VALUES
(19,39,10),
(22,33,9),
(19,57,8),
(39,59,8),
(57,58,9),
(59,63,8),
(59,60,8),
(39,60,6),
(39,63,5),
(39,67,5),
(19,58,6),
(35,56,8),
(35,66,5),
(56,66,7),
(22,53,8),
(33,54,8),
(12,55,7),
(53,54,9),
(53,55,7),
(54,55,7),
(13,61,7),
(26,64,7),
(20,65,7),
(31,68,6),
(9,69,6),
(47,70,8),
(25,62,6),
(11,62,9),
(8,26,7),
(20,26,6),
(64,65,6),
(8,20,5),
(18,34,7),
(18,33,6),
(12,18,6),
(14,34,7),
(10,14,4),
(13,30,8),
(9,30,6),
(6,9,8),
(10,37,5),
(12,32,5),
(23,32,8),
(4,17,6),
(4,23,3),
(1,16,5),
(1,24,4),
(3,27,6),
(2,27,6),
(2,14,4),
(35,38,6),
(15,38,7),
(15,29,4),
(29,31,5),
(5,19,6),
(5,31,4),
(7,36,8),
(7,25,5),
(21,28,3),
(20,28,5),
(47,49,8),
(13,47,6),
(44,47,6),
(44,51,7),
(43,51,5),
(41,52,7),
(50,52,5),
(48,50,5),
(40,42,8),
(42,48,4),
(45,46,8),
(5,46,5);
