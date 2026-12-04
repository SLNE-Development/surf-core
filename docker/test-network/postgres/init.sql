-- Runs once, when the postgres volume is created (docker compose down -v resets it).
--
-- surf-core-microservice creates its own schemas (surf-chat, surf-clan, surf-friends,
-- surf-shrieker, surf-settings, surf-playtime) and public.account itself. In production
-- public.account belongs to the website; here the microservice's SchemaUtils.create makes it.
--
-- surf-core-microservice connects with SURF_DATABASE_SCHEMA=public (compose.yml) and qualifies
-- every feature table with its schema from CoreSchemas (default "surf-core", "surf-chat", ...).
-- "surf-core" (player registry, history, translations) is created here as well, so it exists
-- before the first start.
CREATE SCHEMA IF NOT EXISTS "surf-core";

-- Schema of the Minestom lobby server (surf-minestom-lobby, database.schema in its config.yml).
CREATE SCHEMA IF NOT EXISTS surf_minestom_lobby;

-- Shared LuckPerms storage of Paper, Velocity and Minestom.
CREATE DATABASE luckperms OWNER surf;
