alter table orders
    add column time_slot_id UUID;

update orders o
set time_slot_id = (
    select sts.id
    from table_sessions ts
    join store_tables st on st.id = ts.store_table_id
    join store_time_slots sts on sts.store_id = st.store_id
    where ts.id = o.session_id
      and sts.start_time <= o.ordered_at
      and sts.end_time > o.ordered_at
    order by sts.start_time desc, sts.id
    limit 1
);

alter table orders
    alter column time_slot_id set not null;

alter table orders
    add constraint fk_orders_time_slot
        foreign key (time_slot_id)
        references store_time_slots;

create index idx_orders_time_slot_status_ordered_at
    on orders (time_slot_id, status, ordered_at desc, id desc);
