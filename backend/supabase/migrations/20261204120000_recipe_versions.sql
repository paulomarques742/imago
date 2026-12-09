-- The versions of each photo's edit: the ones named in the editor's history and the ones the app keeps
-- on its own before a batch, a pasted or applied recipe, or a reset.
--
-- One row per version, so a photo with many of them, generated masks included, never meets the 1 MB
-- of a single record. The key is the SHA-1 of the original, as for recipes, then the version's id:
-- the versions follow the photo, wherever it is. Apps that predate this table never ask for it.

create table public.recipe_versions (like public.saved_recipes including all);
alter table public.recipe_versions
    add foreign key (user_id) references auth.users on delete cascade;
alter table public.recipe_versions
    add constraint recipe_versions_key_check check (key ~ '^[0-9a-f]{40}/[0-9A-Za-z-]{1,64}$');

create index recipe_versions_seq_idx on public.recipe_versions (user_id, seq);

alter table public.recipe_versions enable row level security;
revoke all on public.recipe_versions from anon, authenticated;
grant select on public.recipe_versions to authenticated;
create policy recipe_versions_select_own on public.recipe_versions
    for select to authenticated using (user_id = (select auth.uid()));

create trigger keep_revision before update on public.recipe_versions
    for each row execute function private.keep_revision('RECIPE_VERSION');
create trigger signal_change after insert or update on public.recipe_versions
    for each row execute function private.signal_change('RECIPE_VERSION');

create or replace function private.sync_table(p_entity text) returns text
    language sql immutable set search_path = '' as $$
    select case p_entity
        when 'RECIPE' then 'recipes'
        when 'DERIVED_ASSET' then 'derived_assets'
        when 'SAVED_RECIPE' then 'saved_recipes'
        when 'TEMPLATE' then 'composition_templates'
        when 'PROJECT' then 'composition_projects'
        when 'BRAND_KIT' then 'brand_kits'
        when 'BUILT_IN_RECIPE_MARK' then 'built_in_recipe_marks'
        when 'RECIPE_VERSION' then 'recipe_versions'
    end
$$;
