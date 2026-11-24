-- An event can be global: it takes place in every zone of its establishment instead of one. Such an
-- event has no zone, so each event now names its establishment itself; until now that came from its zone.

alter table events add column establishment_id bigint;
update events e set establishment_id = z.establishment_id from zones z where z.id = e.zone_id;
alter table events alter column establishment_id set not null;
alter table events add constraint fk_events_establishment foreign key (establishment_id) references establishments;
alter table events alter column zone_id drop not null;

create index idx_events_establishment_date_time on events (establishment_id, date_time);
