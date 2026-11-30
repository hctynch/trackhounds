-- Confirmed from the hunt's printed sheets on 2026-11-30:
-- endurance keeps its half points, and a dog's owner has a town and a state.

-- 1. Endurance is exactly ten percent of a day's speed and drive per day number (455 on day 1
--    earns 45.5). It used to be cut to whole points, so a dog's total was a whole number; the
--    total can now end in a half or a tenth. The column becomes a decimal one and every dog's
--    total is worked out again from its days: speed and drive plus endurance, added in tenths
--    of a point and divided once so equal totals stay exactly equal.
alter table dogs add column points_exact float default 0 not null;

update dogs
set points_exact = coalesce(
    (select sum(ds.daily_score * (10 + ds.day_day)) from daily_score ds where ds.dog_number = dogs.number),
    0) / 10.0;

alter table dogs drop column points;
alter table dogs rename column points_exact to points;

-- 2. Where the owner is from, printed on the Grand total points sheet.
alter table dogs add column owner_town varchar(255);
alter table dogs add column owner_state varchar(255);
