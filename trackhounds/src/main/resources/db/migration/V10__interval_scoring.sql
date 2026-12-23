-- Asked for on 2026-12-23: the times of the crosses can be scored by intervals instead of by
-- blocks. By blocks, what the program has always done, a day is cut into stretches of the hunt's
-- minutes from its start time and a dog keeps its highest cross in each. By intervals a dog keeps
-- one cross in any stretch of those minutes, wherever it falls, and the crosses kept are the ones
-- that give the dog its highest total for the day. Every hunt there is stays on blocks, so no
-- score changes by this script.
alter table hunt_entity add column interval_scoring boolean default 0 not null;
-- The minutes a dog's day is scored with by intervals; 0 while the day goes by blocks.
alter table daily_score add column interval_minutes integer default 0 not null;
