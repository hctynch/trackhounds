-- Asked for on 2026-12-23: the stakes of a hunt can go by evens and odds instead of by number
-- ranges. The dogs with an even number are one stake and the dogs with an odd number the other;
-- which way round is the hunt's choice. Every hunt there is keeps its number ranges, so no dog
-- changes stake by this script.
alter table hunt_entity add column stakes_by_even_odd boolean default 0 not null;
alter table hunt_entity add column even_numbers_derby boolean default 0 not null;
