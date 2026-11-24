-- A user's email is optional: an owner can create a worker without one. It stays unique among the users
-- that have one; PostgreSQL's unique constraint lets any number of rows have none (null).

alter table users alter column email drop not null;
