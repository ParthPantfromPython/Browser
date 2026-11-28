-- SwapHub catalogue migration. Existing learning-platform tables are not modified.
create table if not exists public.swaphub_categories (
  slug text primary key,
  name text not null,
  icon_emoji text not null default '📱',
  description text not null default '',
  sort_order integer not null default 0,
  is_active boolean not null default true,
  created_at timestamptz not null default now()
);
create table if not exists public.swaphub_apps (
  id uuid primary key default gen_random_uuid(),
  slug text not null unique,
  category_slug text not null references public.swaphub_categories(slug) on update cascade on delete restrict,
  name text not null,
  description text not null default '',
  package_name text not null,
  source_type text not null default 'play_store' check (source_type in ('play_store','website')),
  source_url text not null,
  icon_emoji text not null default '📱',
  featured boolean not null default false,
  is_active boolean not null default true,
  sort_order integer not null default 0,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists swaphub_apps_category_order_idx on public.swaphub_apps(category_slug, sort_order);
create index if not exists swaphub_apps_package_name_idx on public.swaphub_apps(package_name);
alter table public.swaphub_categories enable row level security;
alter table public.swaphub_apps enable row level security;
drop policy if exists "SwapHub categories are publicly readable" on public.swaphub_categories;
create policy "SwapHub categories are publicly readable" on public.swaphub_categories
  for select to anon, authenticated using (is_active);
drop policy if exists "SwapHub apps are publicly readable" on public.swaphub_apps;
create policy "SwapHub apps are publicly readable" on public.swaphub_apps
  for select to anon, authenticated using (is_active);
grant usage on schema public to anon, authenticated;
grant select on public.swaphub_categories, public.swaphub_apps to anon, authenticated;
revoke insert, update, delete on public.swaphub_categories, public.swaphub_apps from anon, authenticated;
