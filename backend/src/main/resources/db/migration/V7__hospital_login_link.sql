-- A hospital and its login share one id. In the PoC they were one row, so one delete removed
-- both. Here the hospital's own login points to its own hospital (hospital_id = id), so the
-- existing app_user_hospital_fk (on delete cascade) deletes the login when the hospital is
-- deleted, exactly as it already deletes the hospital's managers.
-- The reverse link (login deleted -> hospital deleted) is a second foreign key. Both are plain
-- foreign keys; they are dropped when a module is extracted (ADR-017). Insert the hospital row
-- before its login (the login's hospital_id must exist); the reverse key is checked at commit.

-- existing local data: point each hospital login at its own hospital
update identity.app_user u
   set hospital_id = u.id
 where u.role = 'HOSPITAL'
   and u.hospital_id is null
   and exists (select 1 from hospitals.hospital h where h.id = u.id);

alter table hospitals.hospital
    add constraint hospital_login_fk
    foreign key (id) references identity.app_user (id)
    on delete cascade
    deferrable initially deferred;

-- hospital login: hospital_id = own id; manager: any hospital (or none, as the PoC allowed);
-- admins: none
alter table identity.app_user
    add constraint app_user_hospital_by_role_check
    check (case role
               when 'HOSPITAL' then hospital_id is not distinct from id
               when 'HOSPITAL_MANAGER' then true
               else hospital_id is null
           end);
