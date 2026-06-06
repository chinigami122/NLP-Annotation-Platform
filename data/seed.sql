-- Seed data for NLP Annotation Platform
-- Run this AFTER the application has auto-generated the tables

USE nlp_annotation_db;

INSERT INTO personne (id, matricule, email, nom, prenom) VALUES
                                                             (1, 'R1111', 'boudaa@aaa.fr', 'boudaa', 'tarik'),
                                                             (8, 'test', 'test', 'test', 'test');

INSERT INTO role (id, nom_role) VALUES
                                    (1, 'ROLE_ADMIN'),
                                    (4, 'ROLE_USER');

INSERT INTO useraccount (id, account_non_expired, account_non_locked,
                         credentials_non_expired, enabled, username, password, personne_id, role_id) VALUES
                                                                                                         (1, b'1', b'1', b'1', b'1', 'admin',
                                                                                                          '$2a$10$62KhdKS/7z3tpCWTuTSBgumA9yCv/A36zXNldKICXcC9SDuo9EfZC', 1, 1),
                                                                                                         (33, b'1', b'1', b'1', b'1', 'user',
                                                                                                          '$2a$10$wuTw9TJP0Vuhc0iHX/iRRe5VeOQkOvjUhkQ8iisaCF8/KXWPAX1f6', 8, 4);