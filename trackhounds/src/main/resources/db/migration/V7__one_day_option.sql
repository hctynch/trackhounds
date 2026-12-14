-- Asked for on 2026-12-13: a dog can be entered as a "One Day Option". It is a mark on the dog,
-- ticked when the dog is entered and printed beside it on every sheet. No dog has it until
-- somebody ticks it, and nothing about the scoring reads it.
alter table dogs add column one_day_option boolean default 0 not null;
