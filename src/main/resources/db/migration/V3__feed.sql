-- Bilim akışı: dış kaynaklardan (RSS/Atom) toplanan içerikler ve elle girilen etkinlikler

create table if not exists gb_feed_source
(
  id              varchar(36)  not null primary key,
  name            varchar(100) not null,
  url             varchar(500) not null,
  website_url     varchar(500),
  language        varchar(5)   not null,
  item_type       varchar(20)  not null,
  default_category varchar(30) not null,
  is_active       boolean      not null default true,
  last_fetched_at timestamp(0),
  last_error      varchar(500),
  created_by      varchar(255) not null,
  created_at      timestamp(0) not null,
  updated_by      varchar(255),
  updated_at      timestamp(0),
  constraint u__gb_feed_source__url unique (url),
  constraint c__gb_feed_source__item_type check (item_type in ('ARTICLE', 'NEWS', 'PAPER', 'VIDEO', 'EVENT'))
);

create table if not exists gb_feed_item
(
  id             varchar(36)   not null primary key,
  source_id      varchar(36),
  item_type      varchar(20)   not null,
  title          varchar(500)  not null,
  summary        varchar(1000),
  url            varchar(1000) not null,
  image_url      varchar(1000),
  language       varchar(5)    not null,
  category       varchar(30)   not null,
  published_at   timestamp(0)  not null,
  event_start_at timestamp(0),
  event_end_at   timestamp(0),
  event_city     varchar(100),
  is_online      boolean,
  created_by     varchar(255)  not null,
  created_at     timestamp(0)  not null,
  updated_by     varchar(255),
  updated_at     timestamp(0),
  constraint u__gb_feed_item__url unique (url),
  constraint fk__gb_feed_item__source_id foreign key (source_id) references gb_feed_source (id) on delete cascade,
  constraint c__gb_feed_item__item_type check (item_type in ('ARTICLE', 'NEWS', 'PAPER', 'VIDEO', 'EVENT'))
);

create index if not exists i__gb_feed_item__published_at on gb_feed_item (published_at desc);
create index if not exists i__gb_feed_item__item_type on gb_feed_item (item_type);
create index if not exists i__gb_feed_item__event_start_at on gb_feed_item (event_start_at);


-- Başlangıç kaynakları (yeni kaynak eklemek için bu tabloya satır eklemek yeterli)
insert into gb_feed_source (id, name, url, website_url, language, item_type, default_category, created_by, created_at)
values ('2f0b1c1e-5a1d-4c55-9a43-7d1f0d6b6a01', 'Gelecek Bilimde', 'https://www.gelecekbilimde.net/feed/',
        'https://www.gelecekbilimde.net', 'tr', 'ARTICLE', 'GENERAL', 'gelecekbilimde', current_timestamp),
       ('2f0b1c1e-5a1d-4c55-9a43-7d1f0d6b6a02', 'Gelecek Bilimde YouTube',
        'https://www.youtube.com/feeds/videos.xml?channel_id=UC03cpKIZShIWoSBhfVE5bog',
        'https://www.youtube.com/gelecekbilimde', 'tr', 'VIDEO', 'GENERAL', 'gelecekbilimde', current_timestamp),
       ('2f0b1c1e-5a1d-4c55-9a43-7d1f0d6b6a03', 'Evrim Ağacı', 'https://evrimagaci.org/rss.xml',
        'https://evrimagaci.org', 'tr', 'ARTICLE', 'GENERAL', 'gelecekbilimde', current_timestamp),
       ('2f0b1c1e-5a1d-4c55-9a43-7d1f0d6b6a04', 'ScienceDaily', 'https://www.sciencedaily.com/rss/all.xml',
        'https://www.sciencedaily.com', 'en', 'NEWS', 'GENERAL', 'gelecekbilimde', current_timestamp),
       ('2f0b1c1e-5a1d-4c55-9a43-7d1f0d6b6a05', 'NASA', 'https://www.nasa.gov/news-release/feed/',
        'https://www.nasa.gov', 'en', 'NEWS', 'SPACE', 'gelecekbilimde', current_timestamp),
       ('2f0b1c1e-5a1d-4c55-9a43-7d1f0d6b6a06', 'Nature', 'https://www.nature.com/nature.rss',
        'https://www.nature.com', 'en', 'PAPER', 'GENERAL', 'gelecekbilimde', current_timestamp),
       ('2f0b1c1e-5a1d-4c55-9a43-7d1f0d6b6a07', 'Quanta Magazine', 'https://api.quantamagazine.org/feed/',
        'https://www.quantamagazine.org', 'en', 'ARTICLE', 'GENERAL', 'gelecekbilimde', current_timestamp),
       ('2f0b1c1e-5a1d-4c55-9a43-7d1f0d6b6a08', 'Phys.org', 'https://phys.org/rss-feed/',
        'https://phys.org', 'en', 'NEWS', 'GENERAL', 'gelecekbilimde', current_timestamp);

-- Etkinlik ekleme / içerik silme yetkileri (Yönetici ve Moderatör)
insert into gb_permission (id, description, name, is_hidden, created_by, created_at)
values ('7a3f5d2e-1c4b-4e8a-9f6d-2b1c0e9d8a01', 'Bilim Akışına Etkinlik Ekler',
        'feed:event:create', false, 'gelecekbilimde', current_timestamp),
       ('7a3f5d2e-1c4b-4e8a-9f6d-2b1c0e9d8a02', 'Bilim Akışından İçerik Siler',
        'feed:item:delete', false, 'gelecekbilimde', current_timestamp);

insert into gb_role_permission (role_id, permission_id)
values ('c147b5c2-87f7-4bb7-a165-368f639d8c3c', '7a3f5d2e-1c4b-4e8a-9f6d-2b1c0e9d8a01'),
       ('c147b5c2-87f7-4bb7-a165-368f639d8c3c', '7a3f5d2e-1c4b-4e8a-9f6d-2b1c0e9d8a02'),
       ('1ed82a25-d348-4576-b4e6-1f2a7c430ca7', '7a3f5d2e-1c4b-4e8a-9f6d-2b1c0e9d8a01'),
       ('1ed82a25-d348-4576-b4e6-1f2a7c430ca7', '7a3f5d2e-1c4b-4e8a-9f6d-2b1c0e9d8a02');
