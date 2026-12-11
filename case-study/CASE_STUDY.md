# Case Study Scenarios to discuss

## Scenario 1: Cost Allocation and Tracking
**Situation**: The company needs to track and allocate costs accurately across different Warehouses and Stores. The costs include labor, inventory, transportation, and overhead expenses.

**Task**: Discuss the challenges in accurately tracking and allocating costs in a fulfillment environment. Think about what are important considerations for this, what are previous experiences that you have you could related to this problem and elaborate some questions and considerations

**Questions you may have and considerations:**

**Why it matters:** knowing what each warehouse and store really costs is the basis for pricing, network and investment decisions. If people don't trust the numbers, they won't use them.

**Main challenges**
- Many costs are shared (one warehouse serving several stores, one truck carrying goods for several stores), so they have to be split by an agreed rule. That rule is a business decision: it decides who looks expensive.
- Cost data comes from several systems (payroll, warehouse operations, carriers, finance), each with its own timing and level of detail.
- Warehouses and stores must be identified consistently across those systems.

**What I'd want to know before scoping**
- Who uses these numbers, and for which decisions?
- How does finance allocate costs today, and must we match it?
- What level of detail is needed (per warehouse, per store, per product) and how often?
- How reliable is the source data today?

**Previous experience:** I haven't worked on cost allocation directly. I'd start by sitting with finance and operations to understand how costs are split today and which numbers they trust, before designing anything.

**Approach:** start with the largest cost categories and a simple, transparent allocation rule, then refine. Keep the rules visible, so any number can be explained.

## Scenario 2: Cost Optimization Strategies
**Situation**: The company wants to identify and implement cost optimization strategies for its fulfillment operations. The goal is to reduce overall costs without compromising service quality.

**Task**: Discuss potential cost optimization strategies for fulfillment operations and expected outcomes from that. How would you identify, prioritize and implement these strategies?

**Questions you may have and considerations:**

**Why it matters:** fulfilment is a large share of cost, but savings that hurt delivery or availability cost more in lost sales than they save.

**Where savings usually are**
- **Network:** better use of warehouse capacity, and the right warehouse serving each store. This assignment's warehouse-to-store fulfilment feature supports exactly that decision.
- **Inventory:** less excess and slow-moving stock.
- **Labour and transport:** match staffing to demand, consolidate shipments.
- **Process:** remove manual work and re-keying between systems.

**How I'd prioritise and implement**
- Measure first (Scenario 1); you can't optimise what you can't measure.
- Rank ideas by impact versus effort, and start with the biggest cost areas.
- Agree on service guardrails up front (delivery time, availability).
- Pilot in one region, compare results, then roll out.

**What I'd want to know:** the savings target and timeframe, which service levels are non-negotiable, and how much change operations can absorb at once.

**Expected outcome:** lower cost per order and better use of capacity, with service held steady or improved.

## Scenario 3: Integration with Financial Systems
**Situation**: The Cost Control Tool needs to integrate with existing financial systems to ensure accurate and timely cost data. The integration should support real-time data synchronization and reporting.

**Task**: Discuss the importance of integrating the Cost Control Tool with financial systems. What benefits the company would have from that and how would you ensure seamless integration and data synchronization?

**Questions you may have and considerations:**

**Why it matters:** operational costs and the financial books must agree. Otherwise there are two versions of the truth and the tool loses credibility. Integration also means faster decisions on current data and less manual re-keying.

**Making it work**
- Agree on which system owns which data. Finance owns the books; the cost tool owns the operational detail.
- Use shared identifiers for warehouses, stores and cost centres.
- Send data only once it is final (the same principle as the Store task in the code, where the legacy system is told about a change only after it is saved), and reconcile regularly to catch gaps.
- Monitor the integration, so failures are noticed before month-end.

**What I'd want to know before scoping**
- Which financial systems are involved, and how can they be integrated?
- Is real time really needed, or is hourly or daily enough? This has a big effect on cost and complexity.
- What are the audit and security requirements?

## Scenario 4: Budgeting and Forecasting
**Situation**: The company needs to develop budgeting and forecasting capabilities for its fulfillment operations. The goal is to predict future costs and allocate resources effectively.

**Task**: Discuss the importance of budgeting and forecasting in fulfillment operations and what would you take into account designing a system to support accurate budgeting and forecasting?

**Questions you may have and considerations:**

**Why it matters:** fulfilment costs swing with seasons, volumes and rates. Forecasting lets the company plan capacity, staffing and cash ahead instead of reacting, and the budget becomes the yardstick for actual spend.

**What I'd take into account**
- Forecast the drivers (orders, volumes) and multiply by unit costs, so the forecast explains itself and updates when demand changes.
- Use enough history to capture seasonality, with context for one-off changes such as a new or replaced warehouse.
- Support "what if" scenarios: peak season, new stores, warehouse changes.
- Show variances clearly, so the people who own a budget can act on them.
- Start simple, with rolling forecasts, before considering advanced models.

**What I'd want to know before scoping:** the current budgeting process and who owns it, how far ahead decisions need forecasts and how accurate they must be, and which external factors matter most.

## Scenario 5: Cost Control in Warehouse Replacement
**Situation**: The company is planning to replace an existing Warehouse with a new one. The new Warehouse will reuse the Business Unit Code of the old Warehouse. The old Warehouse will be archived, but its cost history must be preserved.

**Task**: Discuss the cost control aspects of replacing a Warehouse. Why is it important to preserve cost history and how this relates to keeping the new Warehouse operation within budget?

**Questions you may have and considerations:**

**Why it matters:** a warehouse replacement is a significant investment, with a transition period during which both sites may run. The business needs to know whether it paid off.

**Why preserve cost history**
- The old warehouse's costs are the baseline for judging the new one: did it deliver the expected savings or capacity?
- That history is also the best starting point for the new warehouse's budget.
- Audit and accounting requirements.

**How it fits the system:** the design already supports this. The old warehouse is archived, not deleted, and the new one reuses the Business Unit Code. Reporting can therefore show one continuous history for the location *and* compare old against new.

**Keeping the new warehouse within budget:** track the one-off transition costs separately from running costs, set the budget from history plus the business case, and watch variances closely in the first months.

**What I'd want to know:** the business case and the KPIs that prove success, how long both sites run in parallel, and how long history must be kept.

## Instructions for Candidates
Before starting the case study, read the [BRIEFING.md](BRIEFING.md) to quickly understand the domain, entities, business rules, and other relevant details.

**Analyze the Scenarios**: Carefully analyze each scenario and consider the tasks provided. To make informed decisions about the project's scope and ensure valuable outcomes, what key information would you seek to gather before defining the boundaries of the work? Your goal is to bridge technical aspects with business value, bringing a high level discussion; no need to deep dive.
