CREATE TABLE `accounts` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`name` text NOT NULL,
	`kind` text NOT NULL,
	`icon` text NOT NULL,
	`color` text NOT NULL,
	`position` integer NOT NULL,
	`archived_at` integer,
	`created_at` integer NOT NULL
);
--> statement-breakpoint
CREATE UNIQUE INDEX `accounts_active_name` ON `accounts` (`name`) WHERE archived_at IS NULL;--> statement-breakpoint
-- Hand-added: account 1 (Cash) holds every existing entry and loan record.
INSERT INTO `accounts` (`id`, `name`, `kind`, `icon`, `color`, `position`, `created_at`) VALUES (1, 'Cash', 'CASH', 'cash', '#1FA37A', 1, CAST(strftime('%s', 'now') AS INTEGER) * 1000);--> statement-breakpoint
-- Hand-written: SQLite can't ADD a column with REFERENCES and a default while
-- foreign keys are on (the app turns them on before migrating), so entries and
-- loan_entries are rebuilt with the new column. Ids and the id counters are kept.
CREATE TABLE `__new_entries` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`amount` integer NOT NULL,
	`currency` text DEFAULT 'BDT' NOT NULL,
	`category_id` integer NOT NULL,
	`account_id` integer DEFAULT 1 NOT NULL,
	`epoch_day` integer NOT NULL,
	`note` text,
	`created_at` integer NOT NULL,
	`updated_at` integer NOT NULL,
	FOREIGN KEY (`category_id`) REFERENCES `categories`(`id`) ON UPDATE no action ON DELETE no action,
	FOREIGN KEY (`account_id`) REFERENCES `accounts`(`id`) ON UPDATE no action ON DELETE no action
);
--> statement-breakpoint
INSERT INTO `__new_entries` (`id`, `amount`, `currency`, `category_id`, `account_id`, `epoch_day`, `note`, `created_at`, `updated_at`)
	SELECT `id`, `amount`, `currency`, `category_id`, 1, `epoch_day`, `note`, `created_at`, `updated_at` FROM `entries`;--> statement-breakpoint
DELETE FROM `sqlite_sequence` WHERE `name` = '__new_entries';--> statement-breakpoint
INSERT INTO `sqlite_sequence` (`name`, `seq`) SELECT '__new_entries', `seq` FROM `sqlite_sequence` WHERE `name` = 'entries';--> statement-breakpoint
DROP TABLE `entries`;--> statement-breakpoint
ALTER TABLE `__new_entries` RENAME TO `entries`;--> statement-breakpoint
CREATE INDEX `entries_day` ON `entries` (`currency`,`epoch_day`);--> statement-breakpoint
CREATE INDEX `entries_category_day` ON `entries` (`category_id`,`epoch_day`);--> statement-breakpoint
CREATE INDEX `entries_account_day` ON `entries` (`account_id`,`epoch_day`);--> statement-breakpoint
CREATE TABLE `__new_loan_entries` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`person_id` integer NOT NULL,
	`dir` text NOT NULL,
	`amount` integer NOT NULL,
	`currency` text DEFAULT 'BDT' NOT NULL,
	`account_id` integer DEFAULT 1 NOT NULL,
	`epoch_day` integer NOT NULL,
	`note` text,
	`created_at` integer NOT NULL,
	FOREIGN KEY (`person_id`) REFERENCES `people`(`id`) ON UPDATE no action ON DELETE no action,
	FOREIGN KEY (`account_id`) REFERENCES `accounts`(`id`) ON UPDATE no action ON DELETE no action
);
--> statement-breakpoint
INSERT INTO `__new_loan_entries` (`id`, `person_id`, `dir`, `amount`, `currency`, `account_id`, `epoch_day`, `note`, `created_at`)
	SELECT `id`, `person_id`, `dir`, `amount`, `currency`, 1, `epoch_day`, `note`, `created_at` FROM `loan_entries`;--> statement-breakpoint
DELETE FROM `sqlite_sequence` WHERE `name` = '__new_loan_entries';--> statement-breakpoint
INSERT INTO `sqlite_sequence` (`name`, `seq`) SELECT '__new_loan_entries', `seq` FROM `sqlite_sequence` WHERE `name` = 'loan_entries';--> statement-breakpoint
DROP TABLE `loan_entries`;--> statement-breakpoint
ALTER TABLE `__new_loan_entries` RENAME TO `loan_entries`;--> statement-breakpoint
CREATE INDEX `loan_entries_person` ON `loan_entries` (`person_id`);--> statement-breakpoint
CREATE INDEX `loan_entries_day` ON `loan_entries` (`currency`,`epoch_day`);--> statement-breakpoint
CREATE INDEX `loan_entries_account_day` ON `loan_entries` (`account_id`,`epoch_day`);--> statement-breakpoint
CREATE TABLE `adjustments` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`account_id` integer NOT NULL,
	`amount` integer NOT NULL,
	`currency` text NOT NULL,
	`epoch_day` integer NOT NULL,
	`note` text,
	`created_at` integer NOT NULL,
	FOREIGN KEY (`account_id`) REFERENCES `accounts`(`id`) ON UPDATE no action ON DELETE no action
);
--> statement-breakpoint
CREATE INDEX `adjustments_day` ON `adjustments` (`currency`,`epoch_day`);--> statement-breakpoint
CREATE INDEX `adjustments_account` ON `adjustments` (`account_id`,`epoch_day`);--> statement-breakpoint
CREATE TABLE `transfers` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`from_account_id` integer NOT NULL,
	`to_account_id` integer NOT NULL,
	`amount` integer NOT NULL,
	`currency` text NOT NULL,
	`epoch_day` integer NOT NULL,
	`note` text,
	`fee_entry_id` integer,
	`created_at` integer NOT NULL,
	`updated_at` integer NOT NULL,
	FOREIGN KEY (`from_account_id`) REFERENCES `accounts`(`id`) ON UPDATE no action ON DELETE no action,
	FOREIGN KEY (`to_account_id`) REFERENCES `accounts`(`id`) ON UPDATE no action ON DELETE no action,
	FOREIGN KEY (`fee_entry_id`) REFERENCES `entries`(`id`) ON UPDATE no action ON DELETE set null
);
--> statement-breakpoint
CREATE INDEX `transfers_day` ON `transfers` (`currency`,`epoch_day`);--> statement-breakpoint
CREATE INDEX `transfers_from` ON `transfers` (`from_account_id`,`epoch_day`);--> statement-breakpoint
CREATE INDEX `transfers_to` ON `transfers` (`to_account_id`,`epoch_day`);
