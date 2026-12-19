-- Asked for on 2026-12-19: the endurance percentage of day 3 can be set for the hunt instead of
-- being 30 in every hunt, and that of day 4 with it. Endurance adds a percentage of a day's speed
-- and drive: 10 on day 1 and 20 on day 2 as before, and on days 3 and 4 what the hunt has here.
-- Every hunt there is keeps 30 and 40, so no total changes by this script.
alter table hunt_entity add column endurance_percent_day3 integer default 30 not null;
alter table hunt_entity add column endurance_percent_day4 integer default 40 not null;
