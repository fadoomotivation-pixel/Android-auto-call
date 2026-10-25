-- The coach learns from the team's own calls.
--
-- The founder: the coach's brain and persona should keep getting stronger on
-- their own, from the telecallers' conversations. Two loops, both nightly:
--
--   1. THE BUYER BOOK (win-harvest mode 'book', _shared/buyerbook.ts). From a
--      company's last 30 days of recorded calls: what buyers keep saying that
--      holds a sale back, how many calls it came up on (counted in code), and
--      what the telecaller said on the calls where the buyer moved forward
--      anyway. Each worry goes into the ONE brain, knowledge_chunks
--      (source_kind 'objection'), so match_knowledge hands it to every rep in
--      that company: the coach's answers, its daily tip, its morning call.
--      This table is the same book in rows, for a manager to read on the AI
--      Coach page. Nothing retrieves from it.
--
--   2. HER FOCUS (rep-persona, no schema change: rep_personas.persona jsonb).
--      Each telecaller's persona now carries one habit to work on, with the
--      words to say, kept for a week. When the week is up the coach checks
--      her newest calls for whether she got better at it, and keeps that in
--      persona.focus_history. The morning call reads her focus out.

create table if not exists public.buyer_book (
  company_id  uuid not null references public.companies(id) on delete cascade,
  slug        text not null,
  -- In the buyer's own simple words: "loan is not approved yet".
  buyer_says  text not null,
  -- Calls it came up on, in the last 30 days.
  calls       int not null,
  -- What moved buyers forward. Null: no call has moved past it yet.
  reply       text,
  -- Moved-forward calls the reply is taken from.
  reply_calls int not null default 0,
  chunk_id    uuid references public.knowledge_chunks(id) on delete set null,
  -- How many calls the whole book was read from.
  built_from  int,
  built_at    timestamptz not null default now(),
  primary key (company_id, slug)
);

alter table public.buyer_book enable row level security;

-- Company-scoped like the brain it mirrors: her company's book, or every
-- company's for the platform admin.
drop policy if exists buyer_book_read on public.buyer_book;
create policy buyer_book_read on public.buyer_book
  for select using (is_super_admin() or company_id = current_company_id());

comment on table public.buyer_book is
  'What buyers keep saying on a company''s calls and what moved them forward. Rebuilt nightly by win-harvest mode book; the coach retrieves the same lines from knowledge_chunks (source_kind objection).';

-- 8:30–9:20 PM IST, two companies a run. Before rep-persona-nightly (9:30 PM),
-- so tonight's personas can borrow tonight's book.
select cron.unschedule(jobname) from cron.job where jobname = 'buyer-book-nightly';

select cron.schedule(
  'buyer-book-nightly',
  '*/10 15 * * *',
  $$
  select net.http_post(
    url := 'https://rqgkzamuohdvttnkluzn.supabase.co/functions/v1/win-harvest',
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'Authorization', 'Bearer ' || (select decrypted_secret from vault.decrypted_secrets where name = 'service_role_key' limit 1)
    ),
    body := jsonb_build_object('mode', 'book', 'limit', 2)
  );
  $$
);
