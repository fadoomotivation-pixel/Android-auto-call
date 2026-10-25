-- The coach calls twice a day.
--
-- The founder: the coach should work on every telecaller's app "as a project
-- manager": a morning call to plan the day, the way big companies start the
-- day, and a check-in at about 4:30 to keep her on track.
--
-- Both are prompts of the ONE assistant engine (MainViewModel.tickAssistant),
-- logged in rep_prompts like its other questions, so v_rep_discipline shows a
-- manager whether she picks up her calls. The check only grows; every
-- existing kind is kept.
alter table public.rep_prompts drop constraint if exists rep_prompts_kind_check;
alter table public.rep_prompts add constraint rep_prompts_kind_check
  check (kind = any (array['visit_check', 'callback_check', 'day_review', 'morning_call', 'evening_call']));
