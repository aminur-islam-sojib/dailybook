CREATE TABLE `categories` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`name` text NOT NULL,
	`type` text NOT NULL,
	`icon` text NOT NULL,
	`is_emoji` integer DEFAULT false NOT NULL,
	`color` text NOT NULL,
	`position` integer NOT NULL,
	`archived_at` integer,
	`created_at` integer NOT NULL
);
--> statement-breakpoint
CREATE UNIQUE INDEX `categories_active_name` ON `categories` (`type`,`name`) WHERE archived_at IS NULL;--> statement-breakpoint
CREATE TABLE `entries` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`amount` integer NOT NULL,
	`currency` text DEFAULT 'BDT' NOT NULL,
	`category_id` integer NOT NULL,
	`epoch_day` integer NOT NULL,
	`note` text,
	`created_at` integer NOT NULL,
	`updated_at` integer NOT NULL,
	FOREIGN KEY (`category_id`) REFERENCES `categories`(`id`) ON UPDATE no action ON DELETE no action
);
--> statement-breakpoint
CREATE INDEX `entries_day` ON `entries` (`currency`,`epoch_day`);--> statement-breakpoint
CREATE INDEX `entries_category_day` ON `entries` (`category_id`,`epoch_day`);--> statement-breakpoint
CREATE TABLE `loan_entries` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`person_id` integer NOT NULL,
	`dir` text NOT NULL,
	`amount` integer NOT NULL,
	`currency` text DEFAULT 'BDT' NOT NULL,
	`epoch_day` integer NOT NULL,
	`note` text,
	`created_at` integer NOT NULL,
	FOREIGN KEY (`person_id`) REFERENCES `people`(`id`) ON UPDATE no action ON DELETE no action
);
--> statement-breakpoint
CREATE INDEX `loan_entries_person` ON `loan_entries` (`person_id`);--> statement-breakpoint
CREATE INDEX `loan_entries_day` ON `loan_entries` (`currency`,`epoch_day`);--> statement-breakpoint
CREATE TABLE `meta` (
	`key` text PRIMARY KEY NOT NULL,
	`value` text NOT NULL
);
--> statement-breakpoint
CREATE TABLE `people` (
	`id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`name` text NOT NULL,
	`phone` text,
	`created_at` integer NOT NULL
);
