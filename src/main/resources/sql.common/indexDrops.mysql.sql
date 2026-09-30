
-- MySQL / MariaDB / TiDB / OceanBase (MySQL mode)
alter table bmsql_warehouse drop primary key;
alter table bmsql_district drop primary key;
alter table bmsql_customer drop primary key;
drop index bmsql_customer_idx1 on bmsql_customer;

alter table bmsql_oorder drop primary key;
drop index bmsql_oorder_idx1 on bmsql_oorder;

alter table bmsql_new_order drop primary key;
alter table bmsql_order_line drop primary key;
alter table bmsql_stock drop primary key;
alter table bmsql_item drop primary key;
