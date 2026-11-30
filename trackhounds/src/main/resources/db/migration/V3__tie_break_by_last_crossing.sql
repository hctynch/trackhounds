-- Ties are broken by the dog's last crossing of the day, counted or not (confirmed 2026-11-30).
-- Until now daily_score.last_cross held the last COUNTED crossing: a later crossing that did not
-- count, because the dog had a higher one in the same scoring interval, was ignored. Bring the
-- stored values of existing hunts in line with the rule. No table or column changes.

-- The time of the last crossing of each dog's day.
update daily_score
set last_cross = (select max(s.time) from score s where s.daily_score_id = daily_score.id)
where exists (select 1 from score s where s.daily_score_id = daily_score.id and s.time is not null);

-- The points the dog got in that crossing (the higher, should two crossings share the minute).
update daily_score
set associated_points = (
    select max(s.points) from score s
    where s.daily_score_id = daily_score.id and s.time = daily_score.last_cross)
where exists (select 1 from score s where s.daily_score_id = daily_score.id and s.time is not null);
