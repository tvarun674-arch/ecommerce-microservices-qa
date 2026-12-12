create table if not exists inventory(id integer primary key,stock integer not null check(stock>=0));
create table if not exists purchases(id varchar(100) primary key,product_id integer references inventory(id),quantity integer not null);
insert into inventory select i,1000 from generate_series(1,50) i on conflict do nothing;
