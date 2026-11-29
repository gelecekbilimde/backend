-- UnifiedPush (Google'sız bildirim) abonelikleri: F-Droid sürümü Sunup, ntfy, NextPush gibi
-- dağıtıcılardan aldığı Web Push uç noktasını konu tercihleriyle birlikte kaydeder.

create table if not exists gb_unifiedpush_subscription
(
  id         varchar(36)   not null primary key,
  endpoint   varchar(1000) not null,
  p256dh     varchar(100)  not null,
  auth       varchar(50)   not null,
  topics     varchar(300)  not null,
  created_by varchar(255)  not null,
  created_at timestamp(0)  not null,
  updated_by varchar(255),
  updated_at timestamp(0),
  constraint u__gb_unifiedpush_subscription__endpoint unique (endpoint)
);

-- VAPID anahtar çifti (RFC 8292): ilk ihtiyaçta sunucu tarafından üretilir, elle ayar gerekmez.
create table if not exists gb_unifiedpush_vapid_key
(
  id          smallint     not null primary key,
  public_key  varchar(100) not null,
  private_key varchar(100) not null,
  created_at  timestamp(0) not null
);
