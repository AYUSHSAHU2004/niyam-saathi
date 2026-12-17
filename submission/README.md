# Round 1 submission: Niyam Saathi

EY Techathon 7.0 · Problem Statement 3 · Challenge III: AI for every business

| File | What it is |
|---|---|
| `Niyam_Saathi_Proposal.pptx` | The proposal deck: problem, market research, alternatives, solution, workflow with app screens, architecture, judging-criteria map, plan, evaluation, demo and references. The demo video is embedded on slide 20. |
| `Niyam_Saathi_Proposal.pdf` | The same deck as a PDF, without the embedded video. |
| `niyam-saathi-demo.mp4` | Concept demo video (about 4.6 minutes, 1080p, narrated and captioned). It covers the five mandatory demo cases. |

- **Code:** https://github.com/AYUSHSAHU2004/niyam-saathi
- **Demo video link:** https://github.com/AYUSHSAHU2004/niyam-saathi/blob/main/submission/niyam-saathi-demo.mp4 (works once this folder is pushed)

## About the demo video

The video shows the **target design** of the Phase 18 interface, not a screen recording of the running app. Every scene is built
from a VERIFIED golden fixture, and every threshold, rule ID and quote comes from `rules/rules.yaml` and `/corpus`. The video
says on screen that it is a concept walkthrough with fictional businesses. Replace it with a real screen recording after Phase 18.

| Case in the brief | Scene | Fixture |
|---|---|---|
| A change in business information that affects the pathway | Namkeen maker corrects turnover from ₹1.2 crore to ₹1.8 crore | `02-turnover-correction` |
| Missing information or documentation | Pickle maker's photo ID address differs from the business address | `07-missing-address-proof` |
| An ambiguous eligibility condition | "Main aate ka kaam karta hoon": mill or repacking? | `08-ambiguous-flour-work` |
| The MSME does not meet a prescribed requirement | Laddoo maker's kitchen opens into the home | `09-production-opens-into-home` |
| Clarification from the authority | Snack maker posts orders to other states | `10-interstate-orders` |

## Market research sources

| Ref | Source | Used for |
|---|---|---|
| R1 | FSSAI documents in `/corpus` (see `corpus/manifest.json`) | Thresholds, rules, dates of the 2026 amendments |
| R2 | FSS (Licensing and Registration) Regulations 2011, p.2: https://foodsafety.delhi.gov.in/sites/default/files/generic_multiple_files/licensing_4_0.pdf | The old ₹12 lakh limit |
| R3 | FSSAI press release, 13 Mar 2026: https://fssai.gov.in/upload/uploadfiles/files/Press%20Release_FSSAI%20Reforms_130326.pdf | ₹12 lakh → ₹1.5 crore, instant registration, no pre-inspection |
| R4 | Petpooja blog, 6 Aug 2026: https://blog.petpooja.com/finance-compliance/foscos-portal-fssai-licence-registration-steps/ | 74.33 lakh active licences and registrations (secondary source, no primary citation given) |
| R5 | The Tribune / ANI, 13 May 2026 (TeamLease RegTech report): https://www.tribuneindia.com/news/business/indias-food-processing-msmes-struggle-under-heavy-compliance-burden-report/ | 24.59 lakh unregistered units (>98%), 3,285 obligations, 130+ changes a year |
| R6 | The Statesman, Dec 2025: https://www.thestatesman.com/business/msme-sector-achieves-key-milestones-in-2025-udyam-registrations-cross-7-3-crore-msme-ministry-1503532923.html | 7.3 crore+ Udyam registrations |
| R7 | Business Standard, 16 Jan 2025 (IAMAI–Kantar 2024): https://www.business-standard.com/industry/news/india-to-exceed-900mn-internet-users-by-2025-125011600669_1.html | 886 million users, 98% Indic-language, 55% rural |
| R8 | Census of India 2011 language data: https://censusindia.gov.in/nada/index.php/catalog/10207 | Hindi 43.63% by mother tongue |
| R9 | Angel One News, 19 Feb 2026: https://www.angelone.in/news/economy/voicera-on-bhashini-govt-services-helpline-will-now-speak-in-your-language | VoicERA voice AI stack on BHASHINI |
| R10 | Velco Legal India fee guide 2026: https://velcolegalindia.com/blog/fssai-license-fees-complete-guide-2026 (also Professional Utilities, Tally Solutions) | Consultant fee range |
| R11 | Sarvam AI API pricing: https://sarvam.ai/api-pricing | Speech-to-text planning price |

The R3 and R5 figures were checked against the page text. Some news sites (R6, R7) block automated reading, so those figures
come from search results and should be opened by hand once before the deck is submitted.
