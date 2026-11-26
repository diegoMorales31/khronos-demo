-- Closing payroll. An owner closes an establishment's payroll up to a day once its pay period has been
-- paid: from then on, no hourly rate of its workers can start, change or be deleted on or before that day,
-- so the staff cost of those days stays as it was paid. Reopening moves the day back, with a reason.
-- payroll_closed_through is that day; null while nothing has been closed.
--
-- Every close and reopen leaves a row in payroll_closing_changes with who did it, when, why, and the day
-- before and after. Those rows are never updated. They go with their establishment. Row-level security as
-- V17 turns on for every other table.

alter table establishments add column payroll_closed_through date;

create sequence payroll_closing_changes_seq start with 1 increment by 50;

create table payroll_closing_changes (
    id bigint not null,
    establishment_id bigint not null,
    action varchar(16) not null,
    -- The closed-through day before and after the change; null when nothing was closed
    previous_closed_through date,
    closed_through date,
    changed_at timestamp(6) with time zone not null,
    changed_by bigint,
    changed_by_name varchar(511) not null,
    reason varchar(255),
    primary key (id),
    constraint ck_payroll_closing_changes_action check (action in ('CLOSED', 'REOPENED')),
    constraint fk_payroll_closing_changes_establishment foreign key (establishment_id) references establishments (id) on delete cascade,
    constraint fk_payroll_closing_changes_changed_by foreign key (changed_by) references users (id) on delete set null
);

create index idx_payroll_closing_changes_establishment on payroll_closing_changes (establishment_id, changed_at);

-- Append-only, as the cash closings' history (V10). The one update allowed is the database itself clearing
-- changed_by when the author's account is deleted.
create function payroll_closing_changes_append_only() returns trigger
    language plpgsql
as $$
begin
    if (new.id, new.establishment_id, new.action, new.previous_closed_through, new.closed_through,
        new.changed_at, new.changed_by_name, new.reason)
            is distinct from
       (old.id, old.establishment_id, old.action, old.previous_closed_through, old.closed_through,
        old.changed_at, old.changed_by_name, old.reason)
       or new.changed_by is not null and new.changed_by is distinct from old.changed_by then
        raise exception 'payroll_closing_changes rows cannot be modified';
    end if;
    return new;
end;
$$;

create trigger payroll_closing_changes_append_only
    before update on payroll_closing_changes
    for each row execute function payroll_closing_changes_append_only();

alter table payroll_closing_changes enable row level security;
