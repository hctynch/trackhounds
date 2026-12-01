-- Hunting and trailing are scored (rules given by the author on 2026-12-01): a judge gives one dog
-- points at a time on a day. Each entry stands alone and counts in full; the points go on the
-- dog's grand total as entered, and endurance is not taken on them.
--
-- A new table only. No dog has such a score yet, so no total has to be worked out again.
create table category_score (
    id integer,
    category varchar(255) check (category in ('HUNTING','TRAILING')),
    day integer not null,
    dog_number varchar(255),
    judge_number integer not null,
    points integer not null,
    time time(6),
    primary key (id)
);
