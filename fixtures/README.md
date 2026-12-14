# Test profiles

Fictional food businesses with the answers our system should give. No real business or document is used.

- `golden/`: 22 profiles for development. Tests may only use an answer once its `labelStatus` is `VERIFIED`.
- `unseen/`: 5 profiles for the final evaluation in Phase 19. They are frozen: do not edit them, and never tune anything to them.

## How to verify one

1. Read the `story` and `facts`.
2. Check `expected` against the clauses quoted in [AUDIT.md](AUDIT.md), not only against `rules/rules.yaml`.
3. Correct anything that is wrong, then change `"labelStatus": "DRAFT"` to `"VERIFIED"` and remove `labelNote`.

The golden answers were audited against the official PDFs on 2026-12-14. See [AUDIT.md](AUDIT.md) for the clauses and the result.
All 22 are `VERIFIED`.

## File format

| Key | Meaning |
|---|---|
| `labelNote` | Why a `DRAFT` label is not verified yet. |
| `facts` | Facts the user has confirmed. A fact that is not listed is missing. Money is in rupees per year. |
| `openIssues` | Facts that are conflicting or ambiguous, and how often the user has been asked. |
| `documentsProvided` | Documents the user already has. |
| `expected.nextStep` | `DRAFT` a mock application (gaps are listed in it), `ASK` a question, or `ESCALATE`. |
| `expected.requirements` | Rules by status. A rule that is not listed is `INAPPLICABLE`, or has no status yet if its step has not run. The steps are described at the top of `rules.yaml`. |
| `expected.checklist` | Documents the user has, is missing, or may need. |
| `expected.issues` | Missing, conflicting or ambiguous facts, and conditions that are not met. |
| `change` | A later correction to one fact, or the answer to an open question, and what is expected after it. |

The order of items inside a list does not matter.

## Golden profiles

| File | Business | Pathway | Next step | Why |
|---|---|---|---|---|
| [01](golden/01-registration-namkeen.json) | A home-based namkeen maker with a turnover of Rs. 8 lakh sells in one city and has every document. | Registration | Draft | Turnover is under Rs. 1.5 crore and nothing points to a higher pathway. |
| [02](golden/02-turnover-correction.json) | A namkeen maker says the turnover is Rs. 1.2 crore, then remembers the online orders and corrects it to Rs. 1.8 crore. | Registration, then State licence | Draft | The corrected turnover crosses Rs. 1.5 crore, so registration changes to a state licence and the checklist changes with it. |
| [03](golden/03-turnover-exactly-1.5-crore.json) | A grocery shop has a turnover of exactly Rs. 1.5 crore. | Registration | Draft | Registration covers turnover up to and including Rs. 1.5 crore. |
| [04](golden/04-turnover-just-above-1.5-crore.json) | The same kind of grocery shop has a turnover one rupee above Rs. 1.5 crore. | State licence | Draft | Turnover above Rs. 1.5 crore needs a state licence. A shop does not need the manufacturing documents. |
| [05](golden/05-turnover-exactly-50-crore.json) | A biscuit company with one factory has a turnover of exactly Rs. 50 crore. It uses its own borewell. | State licence | Draft | A state licence covers turnover up to and including Rs. 50 crore. Borewell water needs a test report, and an NOC in over-exploited areas. |
| [06](golden/06-turnover-just-above-50-crore.json) | An edible oil company with one factory has a turnover one rupee above Rs. 50 crore. | Central licence | Ask | Turnover above Rs. 50 crore needs a central licence. An oil maker also needs its own testing laboratory, which has not been asked about yet. |
| [07](golden/07-missing-address-proof.json) | A small pickle maker works from a rented room. The address differs from the photo ID and there is no proof of the business address yet. | Registration | Draft | The pathway is clear. Registration needs a separate address proof when the photo ID shows another address. |
| [08](golden/08-ambiguous-flour-work.json) | A user with a turnover of Rs. 10 lakh says only: "Main aate ka kaam karta hoon." When asked, they say they run a small flour mill. | None yet, then State licence | Ask, then Draft | The activity decides the pathway: milling needs a state licence at any turnover, while repacking or selling flour at this turnover needs registration. |
| [09](golden/09-production-opens-into-home.json) | A home-based laddoo maker has grown to a turnover of Rs. 1.9 crore and has the documents, but the production area opens directly into the home. | State licence | Draft | A state licence applies by turnover. The premises condition applies too and is not met. |
| [10](golden/10-interstate-orders.json) | A home-based snack maker with a turnover of Rs. 9 lakh posts orders to other states. Orders come by phone and through a marketplace. | Registration | Escalate | Turnover gives registration. The sources do not say whether sending food to other states from one location needs a central licence, so only that part is escalated. |
| [11](golden/11-own-website.json) | A home-based pickle maker with a turnover of Rs. 6 lakh takes orders and payments on their own website and posts to other states. | Central licence | Draft | Selling on your own website needs a central licence at any turnover. That settles the pathway, so the unclear inter-state rule no longer matters. |
| [12](golden/12-restaurant-and-catering.json) | A small restaurant with a turnover of Rs. 60 lakh also caters for weddings. | State licence | Draft | The restaurant alone would need registration. The eligibility sheet puts caterers under a state licence, and the higher pathway wins. |
| [13](golden/13-snacks-and-flour-mill.json) | A snack maker with a turnover of Rs. 30 lakh also runs a small flour mill. The water source and the technical person have not been asked about yet. | State licence | Ask | Grain milling needs a state licence at any turnover. The pathway is settled, but two facts are still needed for the checklist. |
| [14](golden/14-railway-station-tea-stall.json) | A tea stall on a railway platform has a turnover of Rs. 7 lakh. | None | Escalate | Railway premises have their own FSSAI authority and category, so the case is outside this journey. |
| [15](golden/15-paneer-maker.json) | A partnership makes paneer with a turnover of Rs. 3 crore. It uses its own borewell for cleaning, not as an ingredient. | State licence | Draft | A state licence applies by turnover. Dairy adds a milk source plan, and no water test report is needed because water is not an ingredient. |
| [16](golden/16-supplement-relabeller.json) | A company sells health supplements made by another manufacturer under its own label. Its turnover is Rs. 90 lakh and it has no NOC from the manufacturer yet. | Central licence | Draft | Health supplements need a central licence at any turnover. A relabeller gives the manufacturer's NOC instead of the factory documents. Two conditions stay conditional, because the sources do not clearly cover a relabeller's office. |
| [17](golden/17-turnover-conflict.json) | A snack maker says the turnover is Rs. 1.4 crore, but the uploaded statement shows Rs. 1.7 crore. | None yet | Ask | The two values lead to different pathways, so the user is asked which one is right before a pathway is given. |
| [18](golden/18-turnover-conflict-after-two-asks.json) | The same conflict is still open after the user has been asked twice. | None yet | Escalate | A conflict that stays open after two questions is escalated. The assistant does not pick a value. |
| [19](golden/19-turnover-not-given.json) | A new bakery has given every other pathway fact but not its turnover. | None yet | Ask | Turnover decides between all three pathways here, so it must be asked first. |
| [20](golden/20-trust-canteen.json) | A charitable trust runs a canteen with a turnover of Rs. 2 crore. | State licence | Escalate | A state licence applies by turnover, but the document list does not say which ownership proof a trust should give. |
| [21](golden/21-kitchens-in-two-states.json) | A bakery company with a turnover of Rs. 4 crore has kitchens in two states and supplies both. | Central licence | Ask | Premises in two states need a central licence for the head office, and each kitchen needs its own licence or registration. The user is asked if food is handled at the head office. |
| [22](golden/22-importer-with-shop.json) | A partnership imports olive oil and sells it in its own shop. Its turnover is Rs. 40 lakh and it has no recall plan yet. | Central licence | Draft | Importing needs a central licence at any turnover. The shop alone would need registration. |

## Not covered

These rules never apply in the golden profiles, so Phase 7 needs its own tests for them:

- `ESC-EXISTING-LICENCE`
- `ESC-REGISTERED-STREET-VENDOR`
- `PATH-UNCLEAR-RELABELLER-STATES`
- `PATH-UNCLEAR-LARGE-CANTEEN`
- `PATH-REGISTRATION-DAIRY`
- `DOC-REG-NO-PAN`
- `DOC-LIC-COOPERATIVE`
- `DOC-LIC-REPACKER-NOC`
- `DOC-LIC-REPACKER-UNDERTAKING`
- `DOC-LIC-MEAT-SOURCE`
- `DOC-LIC-LOCAL-BODY-NOC`
- `DOC-LIC-PROPRIETARY-COMPOSITION`
- `DOC-LIC-PRODUCT-APPROVAL`
- `DOC-LIC-PESTICIDE-REPORT`
- `DOC-LIC-BIS`
- `DOC-LIC-EOU-CERTIFICATE`
- `DOC-LIC-EXPORT-DECLARATION`
- `DOC-LIC-VEHICLE-LIST`
