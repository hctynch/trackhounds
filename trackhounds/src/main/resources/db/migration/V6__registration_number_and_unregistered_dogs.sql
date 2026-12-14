-- Asked for on 2026-12-13.

-- 1. A dog can carry the number another organization knows it by (letters and digits). Not every
--    hunt uses them, so the column is empty unless it is filled in.
alter table dogs add column registration_number varchar(255);

-- 2. A dog number in a cross that is not registered, and that the scorer skipped: it had no score
--    and left no trace, so nobody could go back to the judge about it. It is kept with its cross
--    now: the number as it was written down and the place it had in the crossing order (counted
--    from 0 among every dog of the cross, the skipped ones included). It has no points.
create table unregistered_dog (
    id integer,
    cross_id bigint,
    cross_position integer not null,
    dog_number varchar(255),
    primary key (id)
);
