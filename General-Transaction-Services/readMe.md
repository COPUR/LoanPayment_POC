	1.	Subscribes to Kafka topics (general-transactions, payment-events, trade-finance-events, etc.).
	2.	Stores each incoming event in EventEntity table for event sourcing.
	3.	Possibly processes these events by:
	    •	Forwarding to specialized services (CrossBorderPaymentService, TradeFinanceService, etc.).
	    •	Handling partial failures or orchestrating a saga with compensation events if needed.
	4.	Optionally publishes new events on Kafka for further integration.
	5.	Provides REST endpoints for querying event logs, or for admin tasks.
 if a payment fails after partially updating a loan schedule, then implement a saga approach to compensate.
 This might mean publishing a LoanScheduleRollback event, or calling the Loan service to revert changes. 
 The GeneralTransactionService is the central place to keep track of all events and orchestrate or store the saga state.

This is a POC blueprint for a flexible, 
event-driven Transaction Banking layer
with cross‐functional domain coverage 
(payments, trade finance, liquidity management, etc.).