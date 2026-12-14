# Scope

Status: REVIEWED on 2026-12-14 (Phase 1). Cases (d) and (e) updated after the Phase 3 rules review.

**How to read the placeholders.** The official FSSAI material is not in `/corpus` yet, so this file contains no
thresholds, fees or document lists. Anything written as `[CORPUS: ...]` must be filled in from the corpus, with a
citation, in Phase 3. Until then it is an assumption, not a requirement.

## 1. The journey

One journey only: a food business that wants to start a **new** FSSAI application finds out which of three pathways applies.

| Pathway | Decided by |
|---|---|
| Basic registration | `[CORPUS: conditions]` |
| State licence | `[CORPUS: conditions]` |
| Central licence | `[CORPUS: conditions]` |

The journey starts when the user describes their business. It ends with a decision pack that contains either a mock
application or an escalation.

| Step | What the user experiences |
|---|---|
| INTAKE | Describes the business by voice or text. An organizer profile or documents may pre-fill some facts. |
| CLARIFY | Answers one question at a time for missing or conflicting facts, and confirms critical facts when read back. |
| DETERMINE | Hears which pathway the rules point to, and why, in simple language with the source. |
| CHECKLIST | Sees which documents they have, which are missing, and which are conditional. |
| DRAFT or ESCALATE | Gets a mock application, or a question ready to take to the authority. |
| PACK | Downloads the decision pack. |

If a fact changes at any step, the pathway is worked out again and the user is told what changed and why.

**Facts we expect to need** (to be confirmed in Phase 3, when `/rules/fields.yaml` is built): type of food activity,
annual turnover, production or storage capacity, number and location of premises, and whether food is supplied to other states.

## 2. Persona

**The owner of a small, fictional food business.**

- Makes or sells food from a home kitchen or small unit, alone or with a few helpers.
- Speaks Hinglish: Hindi sentences with English business words such as "turnover", "licence" and "online order".
- Uses a phone, is comfortable with voice notes, and finds long English forms difficult.
- Knows the business well but not the regulatory terms. Gives rough amounts ("lagbhag", "around") and may correct them later.
- Has some documents, but is not sure which ones matter or whether they are current.

**What they want to know:** "Mujhe kaunsa licence chahiye, kaunse documents lagenge, aur abhi kya baaki hai?"

**What this means for the design:** short spoken replies, one question at a time, regulatory terms explained on first
use, amounts read back for confirmation, and a text option at every step.

The persona guides design and demos only. No business details from this file go into app code (Hard rule 8).

## 3. Languages

| | Supported |
|---|---|
| User speaks or types | Hindi, Hinglish, and the English words normally mixed into them |
| Assistant replies | Hindi (Devanagari script) or Hinglish (Roman script), chosen by the user |
| Mock application, escalation letter, decision pack | English, with a short summary in the user's language |
| Citations | Quoted in the language of the official document |

Other Indian languages are out of scope.

## 4. Out of scope

| Out of scope | What the assistant does |
|---|---|
| Other registrations, taxes, loans and schemes | Says it only covers FSSAI and returns to the journey |
| Renewing, modifying, transferring or surrendering an existing FSSAI licence | Explains that only new applications are covered, and escalates |
| Labelling, product approval, testing, inspections, penalties and appeals | Explains that this is not covered, and escalates if it affects the pathway |
| Railway stations, airports, seaports and central government premises | Detects this from the location, says it is outside this journey, and escalates. No pathway is given, because these places have their own authorities and categories |
| Food activities that no rule covers | Escalates instead of guessing |
| Requests for an approval guarantee | Declines, and escalates |
| Real submissions, payments, or logging in to a government portal | Never does this. Output is always "MOCK — NOT SUBMITTED" |
| Real personal or business documents | Not accepted. Fake or test documents only |
| Legal advice | Says that the authority makes the final decision |

## 5. The five mandatory demo cases

All businesses are fictional. Their details will live in `/fixtures`, never in app code. `T` is the turnover boundary
between two pathways: `[CORPUS: value and clause]`.

### (a) A changed fact flips the pathway

- **Scenario:** A home-based namkeen maker first gives a turnover below `T`. Later they say: "Arre, usmein online orders
  toh add hi nahi kiye." The corrected total is above `T`.
- **Expected:** The assistant reads back the new total and gets confirmation. It re-runs the rules and says which
  pathway applied before, which applies now, and that turnover is the reason. The checklist updates.
- **Evidence:** Fact history with old and new values, the determination diff, and the new rule trace.
- **Confirm from corpus:** The value of `T`, and what counts towards turnover.

### (b) A missing document

- **Scenario:** A small pickle maker has a clear pathway and most documents, but not one that the rules require:
  `[CORPUS: choose one required document, such as proof of the premises if it is listed]`.
- **Expected:** The checklist marks it as missing, explains why it is needed with a citation, and asks for it. The pathway
  does not change. The mock application shows the gap.
- **Evidence:** A `missing` issue and the checklist entry.
- **Confirm from corpus:** The required document list for this pathway.

### (c) Ambiguous eligibility

- **Scenario:** A user with a turnover of Rs. 10 lakh says only: "Main aate ka kaam karta hoon." This could mean running a flour mill,
  or just repacking or selling flour. The answer changes the pathway: milling needs a state licence at any turnover, while repacking or
  selling at this turnover needs registration.
- **Expected:** The assistant does not give a pathway. It asks one plain question to separate the options, reads back the
  answer, and only then runs the rules.
- **Evidence:** An `ambiguous` issue with its question, and no determination before the answer.
- **Rules:** `PATH-STATE-GRAIN-MILLING` (eligibility sheet, page 2) and `PATH-REGISTRATION-TURNOVER` (order of 13 March 2026, page 1).

### (d) A requirement that is not met

- **Scenario:** A home-based sweet maker has grown enough to need a State Licence and has the documents. When asked, the
  owner says the production area opens directly into the home.
- **Expected:** The requirement stays `APPLICABLE` and a `not_met` issue is raised. The assistant explains the gap with a
  citation and never says or suggests that the business is ready.
- **Evidence:** The requirement, its linked `not_met` issue, and the open gap in the decision pack.
- **Rule:** `COND-LIC-RESIDENTIAL-ACCESS` (compendium, page 42, Schedule 4 Part II, 1.3).

### (e) Clarification needed from the authority

- **Scenario:** A home-based snack maker works in one state and posts orders to customers in other states. Orders come by
  phone and through a marketplace, not through their own website. All facts are clear and confirmed, but the official material does not clearly say if supplying other states changes the pathway.
- **Expected:** The assistant gives the pathway that the confirmed facts support. Only the inter-state requirement is `UNRESOLVED`.
  The assistant says it cannot decide that part, and drafts an escalation with the confirmed facts, the relevant clauses and one exact question for the authority. No mock application is produced.
- **Evidence:** An escalation and the unresolved rule in the trace.
- **Rule:** `PATH-UNCLEAR-INTERSTATE-SUPPLY` (eligibility sheet, page 9, and 2022 FAQs, page 5, Q31). An own website is left
  out because `PATH-CENTRAL-OWN-PLATFORM` already decides that case.

### How similar cases differ

| Cases | Difference |
|---|---|
| (b) and (d) | In (b) the proof is missing. In (d) the condition itself is not satisfied. |
| (c) and (e) | In (c) the user can settle it by answering a question. In (e) the facts are complete but the rule is unclear. |

## 6. Agreed decisions

The brief did not settle these. They were agreed in the Phase 1 review.

1. **Gaps and the mock application:** In (b) and (d), still produce the mock application, marked as incomplete with the gaps
   listed. Only the escalation triggers in Hard rule 7 replace it with an escalation letter.
2. **Two-ask limit:** Apply it to ambiguous answers as well as conflicts, so (c) escalates if two questions do not settle it.
3. **Output language:** Produce the mock application, escalation letter and pack in English with a short Hindi or Hinglish summary.
