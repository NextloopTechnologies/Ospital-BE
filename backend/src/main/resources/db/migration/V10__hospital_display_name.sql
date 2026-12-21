-- The PoC keeps two names on a hospital login: User.name (shown on claims, patients and managers)
-- and User.hospitalName (shown by the user routes). Keep both: name stays, hospital_name is new.
alter table hospitals.hospital add column hospital_name varchar(255);
update hospitals.hospital set hospital_name = name;
