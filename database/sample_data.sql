-- Optional sample data so the pages are not empty while you try the app.
-- Run it after the server has started once (so the tables exist):
--   mysql -u society_app -p society_db < database/sample_data.sql
-- With the Docker setup:
--   docker compose exec -T db sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' < database/sample_data.sql

INSERT INTO events (title, description, event_date, start_time, end_time, location, created_by) VALUES
('Residence Welcome BBQ', 'Meet your floor and your Residence Assistants. Burgers, veggie options and games on the lawn.', DATE_ADD(CURDATE(), INTERVAL 5 DAY), '17:00', '19:30', 'Residence Courtyard', 'admin'),
('Floor Meeting: Winter Term', 'Quick update on quiet hours, guest rules and the winter break move-out process. All residents please attend.', DATE_ADD(CURDATE(), INTERVAL 9 DAY), '19:00', '20:00', 'Common Room, Block A', 'admin'),
('Exam Stress Buster', 'Free snacks, colouring, board games and a visit from therapy dogs.', DATE_ADD(CURDATE(), INTERVAL 14 DAY), '13:00', '16:00', 'Residence Lounge', 'admin'),
('Movie Night', 'Popcorn and a crowd-voted movie on the big screen.', DATE_SUB(CURDATE(), INTERVAL 3 DAY), '20:00', '22:30', 'Residence Lounge', 'admin');

INSERT INTO visitors (visitor_name, phone, purpose, block, room, resident_name, vehicle_no, people_count, notes, entry_time, exit_time, added_by) VALUES
('Sarah Thompson',   '306-555-0142', 'Guest',            'A', '214', 'Emily Thompson', '123 ABC', 2, 'Parent visit',      NOW() - INTERVAL 3 HOUR,     NOW() - INTERVAL 1 HOUR,     'admin'),
('SkipTheDishes',    '306-555-0177', 'Delivery',         'B', '305', 'Jordan Lee',     NULL,      1, 'Food order',        NOW() - INTERVAL 50 MINUTE,  NOW() - INTERVAL 45 MINUTE,  'admin'),
('Facilities - HVAC','306-555-0100', 'Service / repair', 'C', '112', NULL,             NULL,      1, 'Heater not working', NOW() - INTERVAL 30 MINUTE,  NULL,                        'admin'),
('Arjun Patel',      '306-555-0199', 'Guest',            'A', '1203','Priya Patel',    'XYZ 789', 1, NULL,                NOW() - INTERVAL 1 DAY,      NOW() - INTERVAL 20 HOUR,    'admin');
