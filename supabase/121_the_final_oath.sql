-- Part 121: the game is now called "The Final Oath". Run after part 120.
-- Renames what players read: the system sender on mail and room chat, the welcome mail,
-- and two names taken from the old title (a gold node and the Warfare capstone tech).

-- the system sender and the welcome mail, from now on
DO $patch$
DECLARE f text; o regprocedure; d text; n text;
BEGIN
  FOREACH f IN ARRAY ARRAY['cf_system_mail(uuid,text,text)', 'cf_room_note(uuid,text)', 'cf_welcome_mail()'] LOOP
    BEGIN o := f::regprocedure; EXCEPTION WHEN undefined_function THEN CONTINUE; END;
    d := pg_get_functiondef(o);
    n := replace(replace(d, '''Welcome to Crownfall''', '''Welcome to The Final Oath'''), '''Crownfall''', '''The Final Oath''');
    IF n <> d THEN EXECUTE n; END IF;
  END LOOP;
END $patch$;

-- what's already there
UPDATE mail SET sender_name = 'The Final Oath' WHERE kind = 'SYSTEM' AND sender_name = 'Crownfall';
UPDATE mail SET subject = 'Welcome to The Final Oath' WHERE subject = 'Welcome to Crownfall';
UPDATE chat_messages SET sender_name = 'The Final Oath' WHERE kind = 'SYSTEM' AND sender_name = 'Crownfall';
UPDATE world_nodes SET name = 'Oathsworn Aureate Pit' WHERE name = 'Crownfall Aureate Pit';
UPDATE alliance_tech_nodes SET title = 'Oathsworn Supremacy' WHERE node = 'all_total_war';
