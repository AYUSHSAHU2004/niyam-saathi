# Audit of the test profiles

Date: 2026-12-14. First audit and second audit, after the rule fixes, on the same day.

**Result:** all 22 golden profiles are `VERIFIED`. Case 16 was the last one, after the owner accepted review item 10.

Each golden answer was checked in two separate ways, and both had to match the label completely:

1. Worked out again from the clauses below, without reading `rules.yaml`.
2. Worked out by running every rule in `rules.yaml`.

A label is only `VERIFIED` if both match, every requirement in it has a clause quote, and none of its rules is still `NEEDS_REVIEW`.
The same assistant wrote the rules, the labels and both checks, so this is not a second opinion from a person. It is our reading of the sources, not an official FSSAI interpretation.

The unseen profiles were not opened or changed in the second audit. Section 4 says what that means for them.

## 1. Golden profiles

Every state and central licence also needs the Annexure 1 declaration: "it will be accompanied by a self-attested declaration in the format provided in the Annexure-1 and copies of documents mentioned in the Annexure 2 of Schedule-2" (compendium, p. 5, Reg. 2.1.3).

| Case | Answer | Changed since the first draft | Main clauses | Label |
|---|---|---|---|---|
| 01 | Registration, draft | None | "Turnover up to Rs. 1.5 crore" (2026 threshold order, p. 1, Para 3 table) | VERIFIED |
| 02 | Registration, draft. Then state licence, draft | Added the Annexure 1 declaration. Photo ID and address proof are two items. | "Turnover up to Rs. 1.5 crore" (2026 threshold order, p. 1, Para 3 table)<br>"Turnover above Rs. 1.5 crore and up to Rs. 50 crore" (2026 threshold order, p. 1, Para 3 table)<br>"Photo I.D and address proof issued by Government authority of Proprietor/ Partner/ Director(s)/Authorised Signatory" (2021 document order, p. 2, List A1, 2 (= B1, 2)) | VERIFIED |
| 03 | Registration, draft | None | "Turnover up to Rs. 1.5 crore" (2026 threshold order, p. 1, Para 3 table) | VERIFIED |
| 04 | State licence, draft | Added the Annexure 1 declaration and the conditional technical person rule. | "Turnover above Rs. 1.5 crore and up to Rs. 50 crore" (2026 threshold order, p. 1, Para 3 table) | VERIFIED |
| 05 | State licence, draft | Added the Annexure 1 declaration. | "Turnover above Rs. 1.5 crore and up to Rs. 50 crore" (2026 threshold order, p. 1, Para 3 table) | VERIFIED |
| 06 | Central licence, ask | Added the laboratory condition, so the next step is now to ask about it. Added the Annexure 1 declaration. | "Turnover above 50 Cr" (2026 threshold order, p. 1, Para 3 table)<br>"No producer or manufacturer of vegetable oil, edible oil and their products shall be eligible for license under this Act, unless he has own laboratory facility for analytical testing of samples" (compendium, p. 23, Sch. 2 Annexure 3, other condition 4) | VERIFIED |
| 07 | Registration, draft | None | "Turnover up to Rs. 1.5 crore" (2026 threshold order, p. 1, Para 3 table)<br>"Proof of Address of Businesses activity (if address is other than as mentioned in Photo ID Card)" (registration document list, p. 1, Item 3) | VERIFIED |
| 08 | None, ask. Then state licence, draft | Facts changed from spices to flour, so that the answer changes the pathway. Added the answer as a `change`. | "All Grains, Cereals, Pulses Milling units without any limit on turnover threshold State License" (eligibility sheet, p. 2, General manufacturing)<br>"Turnover up to Rs. 1.5 crore" (2026 threshold order, p. 1, Para 3 table) | VERIFIED |
| 09 | State licence, draft | Added the Annexure 1 declaration. The user has it, as the story says. | "Turnover above Rs. 1.5 crore and up to Rs. 50 crore" (2026 threshold order, p. 1, Para 3 table)<br>"The manufacturing premise should not have direct access to any residential area" (compendium, p. 42, Sch. 4 Part II, 1.3) | VERIFIED |
| 10 | Registration, escalate | Registration is given. Only the inter-state part is unresolved and escalated. | "Turnover up to Rs. 1.5 crore" (2026 threshold order, p. 1, Para 3 table)<br>"food business activities in two or more States/UTs" (eligibility sheet, p. 9, Head Office/Registered Office)<br>"food business premises located in two or more States" (2022 FAQ, p. 5, Q31) | VERIFIED |
| 11 | Central licence, draft | Removed the shared workspace papers, because food is made there. Added the Annexure 1 declaration. | "Yes, FBOs selling their products through their own e-Commerce platform are required to obtain FSSAI License under e-Commerce category also" (2022 FAQ, p. 11, Q80)<br>"any person/Company who owns, operates, or manages a digital or electronic facility or platform for electronic commerce" (2022 FAQ, p. 17, Q117)<br>"facilitated through the internet. No restriction on turnover threshold Central License" (eligibility sheet, p. 6, E-Commerce) | VERIFIED |
| 12 | State licence, draft | Technical person is conditional. Added the Annexure 1 declaration. | "Annual Turnover up to 50 Cr State License" (eligibility sheet, p. 7, Caterer)<br>"distributes foods including in any religious or social gathering, except a caterer" (March 2026 gazette, p. 4, Reg. 1.2.1(4))<br>"Employ at least one technical person to supervise the production process" (compendium, p. 22, Sch. 2 Annexure 3, condition 4) | VERIFIED |
| 13 | State licence, ask | Added the Annexure 1 declaration. | "All Grains, Cereals, Pulses Milling units without any limit on turnover threshold State License" (eligibility sheet, p. 2, General manufacturing) | VERIFIED |
| 14 | None, escalate | Reason now says the place is outside this journey. Still escalated with no pathway. | "Central Registration [Railways]" (eligibility sheet, p. 9, Railway Stations)<br>"FSSAI license/Registration for food premises under Railways are issued by the Indian Railways Designated Officers/Registering Authorities" (2022 FAQ, p. 2, Q9) | VERIFIED |
| 15 | State licence, draft | Added the Annexure 1 declaration. | "Turnover above Rs. 1.5 crore and up to Rs. 50 crore" (2026 threshold order, p. 1, Para 3 table)<br>"Source or procurement plan for milk" (2021 document order, p. 3, List B2, Dairy Processing) | VERIFIED |
| 16 | Central licence, draft | Technical person and residential access are conditional. Added the Annexure 1 declaration. | "No restriction on turnover threshold Central License" (eligibility sheet, p. 3, Food or Health Supplements and Nutraceuticals etc.)<br>"#Relabellers shall upload NOC from Manufacturers against Sr. no. 6,7,8,9 of list B1" (2021 document order, p. 3, List B2, Relabellers and Repackers)<br>"Relabellers are deemed manufacturers and shall ensure all Schedule 4 conditions are laid down for manufacturers" (2022 FAQ, p. 12, Q84) | VERIFIED |
| 17 | None, ask | None | "Turnover up to Rs. 1.5 crore" (2026 threshold order, p. 1, Para 3 table)<br>"Turnover above Rs. 1.5 crore and up to Rs. 50 crore" (2026 threshold order, p. 1, Para 3 table) | VERIFIED |
| 18 | None, escalate | None. The two-ask limit is our own Hard rule 7. | "Turnover up to Rs. 1.5 crore" (2026 threshold order, p. 1, Para 3 table)<br>"Turnover above Rs. 1.5 crore and up to Rs. 50 crore" (2026 threshold order, p. 1, Para 3 table) | VERIFIED |
| 19 | None, ask | None | "Turnover up to Rs. 1.5 crore" (2026 threshold order, p. 1, Para 3 table)<br>"Turnover above Rs. 1.5 crore and up to Rs. 50 crore" (2026 threshold order, p. 1, Para 3 table)<br>"Turnover above 50 Cr" (2026 threshold order, p. 1, Para 3 table) | VERIFIED |
| 20 | State licence, escalate | Technical person is conditional. Added the Annexure 1 declaration. The trust document is still escalated. | "Turnover above Rs. 1.5 crore and up to Rs. 50 crore" (2026 threshold order, p. 1, Para 3 table)<br>"Partnership Deed/Self Declaration for Proprietorship/Memorandum & Articles of Association towards the constitution of the firm/ Copy of certificate obtained under Coop Act - 1861/Multi State Coop Act - 2002 in case of Cooperatives" (2021 document order, p. 2, List A1, 4 (= B1, 4)) | VERIFIED |
| 21 | Central licence, ask | Added each unit's own licence. The factory documents wait for one question about the head office. | "he is required to obtain a Central License for his Registered Office or Head Office in addition to the license/registration for each unit/premise" (2022 FAQ, p. 5, Q31)<br>"A separate license or registration has to be obtained for each unit/premise depending upon that unit’s capacity or turnover" (2022 FAQ, p. 5, Q31)<br>"if there is any food business activity conducted on Registered Office/Head Office premise, the same shall also be incorporated in Head Office License" (2022 FAQ, p. 5, Q31) | VERIFIED |
| 22 | Central licence, draft | Added the Annexure 1 declaration and the conditional technical person rule. | "all Importers need to obtain FSSAI Central License under Importer Category" (2022 FAQ, p. 13, Q93)<br>"Recall Pan" (2021 document order, p. 2, List A2, Importer 2; Head Office/eCommerce 1) | VERIFIED |

## 2. Readings behind some answers

**Case 02.** Photo ID **and** address proof, not "or": "Photo I.D and address proof issued by Government authority of Proprietor/ Partner/ Director(s)/Authorised Signatory" (2021 document order, p. 2, List A1, 2 (= B1, 2)).

**Case 10.** The sheet says "activities" in two or more states and the FAQ says "premises" in two or more states. The sources do not settle it, so only that part is escalated.

**Case 11.** The FAQ asks about a seller's own platform and answers it directly, so this is not ambiguous. The FAQ is from 2022 and says "platform", not "website".
A website that takes orders and payments fits its "digital or electronic facility or platform" (p. 17, Q117).

**Case 12.** The sheet has no registration row for caterers, and the regulation leaves caterers out of petty food businesses.

**Case 20.** The order accepts trusts as applicants: "List of Directors/Partners/Proprietor/Executive Members of Society/Trust with full address and contact details with nomination of authorized signatory" (2021 document order, p. 2, List A1, 1 (= B1, 1)). Its ownership proof list does not say what a trust gives.

## 3. Rule fixes applied

Explicit text became a rule. A reading that needs interpretation became `CONDITIONAL` or `UNRESOLVED`.

| No. | What changed | Result | Clause |
|---|---|---|---|
| R1 | New `DOC-LIC-DECLARATION` for both licences | Rule | "it will be accompanied by a self-attested declaration in the format provided in the Annexure-1" (compendium, p. 5, Regulation 2.1.3) |
| R2 | An unclear rule no longer hides the pathway that the facts support. Missing facts still do. | Evaluation step 4 | "food business activities in two or more States/UTs" (eligibility sheet, p. 9, Head Office/Registered Office)<br>"food business premises located in two or more States" (2022 FAQ, p. 5, Q31) |
| R3 | New `COND-LIC-OIL-LABORATORY` and field `has_own_laboratory` | Rule | "No producer or manufacturer of vegetable oil, edible oil and their products shall be eligible for license under this Act, unless he has own laboratory facility for analytical testing of samples" (compendium, p. 23, Schedule 2, Annexure 3, other condition 4)<br>"FBOs involved in manufacturing/processing of Oils shall have an in-house laboratory facility for analytical testing of products" (2022 FAQ, p. 7, Q49) |
| R4 | New `COND-LIC-TECHNICAL-PERSON-OTHER` for businesses that do not manufacture at the licensed premises, with a note that "production process" is not defined | `CONDITIONAL` | "All Food Business Operators shall ensure that the following conditions are complied with at all times" (compendium, p. 22, Schedule 2, Annexure 3)<br>"Employ at least one technical person to supervise the production process" (compendium, p. 22, Schedule 2, Annexure 3, condition 4) |
| R5 | New `COND-LIC-RESIDENTIAL-ACCESS-RELABELLER`. The FAQ is explicit that relabellers follow the manufacturer conditions, but not that their office is a "manufacturing premise". | `CONDITIONAL` | "Relabellers are deemed manufacturers and shall ensure all Schedule 4 conditions are laid down for manufacturers" (2022 FAQ, p. 12, Q84)<br>"The manufacturing premise should not have direct access to any residential area" (compendium, p. 42, Schedule 4, Part II, 1.3) |
| R6 | `DOC-LIC-SHARED-WORKSPACE` no longer covers food vending establishments, or online sellers that make or serve food there. It now mentions the IE code address. | Stays `CONDITIONAL` | "where activities are limited to office-related functions or record-keeping tasks and not for any storage of food items" (shared workspace advisory, p. 1, Paragraph 2)<br>"an additional document such as GST, PAN/TAN or CIN (whichever is possessed) is also required to be enclosed" (shared workspace advisory, p. 1, Paragraph 2)<br>"issued on same location" (shared workspace advisory, p. 1, Paragraph 2, items iii and iv) |
| R7 | Photo ID and address proof are two documents | Rule | "Photo I.D and address proof issued by Government authority of Proprietor/Partner/" (2021 document order, p. 2, List A1, item 2)<br>"address proof issued by Government authority of Proprietor/Partner/" (2021 document order, p. 3, List B1, item 2) |
| R8 | New `DOC-LIC-UNIT-LICENCES` and field `head_office_has_food_activity`. The factory documents apply to the head office licence only if food is handled there. Each unit needs its own run of the journey. | Rule | "A separate license or registration has to be obtained for each unit/premise depending upon that unit's capacity or turnover" (2022 FAQ, p. 5, Q31)<br>"if there is any food business activity conducted on Registered Office/Head Office premise, the same shall also be incorporated in Head Office License" (2022 FAQ, p. 5, Q31) |
| R9 | `ESC-SPECIAL-PREMISES` says the place is outside this journey and escalates. No railway rules were built. | Out of scope | "Food Business Activities at premises of Airport/Seaport" (eligibility sheet, p. 8, Central Government Agencies, Airport/Seaport and Railway Stations)<br>"Central Registration [Railways]" (eligibility sheet, p. 9, Railway Stations)<br>"Who will issue licenses to food business operators under railway premises?" (2022 FAQ, p. 2, Q9 and Q10) |
| R10 | New `DOC-LIC-REPACKER-UNDERTAKING`, next to the NOC | `CONDITIONAL` | "he shall give an undertaking on his letterhead while applying for license" (2022 FAQ, p. 18, Q120) |
| R11 | New `PATH-UNCLEAR-LARGE-CANTEEN` above Rs. 50 crore | `UNRESOLVED` | "Turnover above 50 Cr" (2026 threshold order, p. 1, Paragraph 3)<br>"Annual Turnover more than 1.5 Cr State License" (eligibility sheet, p. 7, Club/Canteen and Food Vending Establishment) |
| R12 | New `DOC-LIC-BIS` and `DOC-LIC-EOU-CERTIFICATE` | `CONDITIONAL`, because the profile cannot tell mineral water from carbonated water, or if the scheme is used | "FBO has to mandatorily upload a copy of BIS license or copy of the letter indicating recording of application for BIS license" (2022 FAQ, p. 15, Q100)<br>"Ministry of Commerce Certificate for 100% EOU (if availing the Scheme)" (2021 document order, p. 4, List B3, item 3) |
| R13 | New `PATH-UNCLEAR-RELABELLER-STATES` and field `manufacturers_in_multiple_states` | `UNRESOLVED` | "the number of States/UTs where third-party manufacturers are located shall be considered" (2022 FAQ, p. 10, Q71)<br>"This supersedes all other earlier orders and regulations with respect to turnover thresholds or criteria" (2026 threshold order, p. 1, Paragraph 4) |

No golden profile uses R10 to R13. The tests in `rules/test_rules.py` check when they apply.

## 4. Unseen profiles

They were read once, in the first audit. From 2026-12-14 they are frozen: not edited, and not used for tuning.

| Profile | Label | Result of the first audit |
|---|---|---|
| u1 | DRAFT | Pathway matches. The Annexure 1 declaration is missing from the label. |
| u2 | VERIFIED | Matches |
| u3 | DRAFT | Pathway matches. The Annexure 1 declaration is missing, and the facts leave out the sales in India that the story mentions. |
| u4 | VERIFIED | Matches |
| u5 | VERIFIED | Matches |

u1 and u3 still use the old combined document `photo_id_and_address_proof`, which R7 split in two. Decide before Phase 19 if their labels are
corrected then or if these two are left out of the checklist score. R10 came from reading u1 in the first audit, before the freeze.

## 5. Clause for every requirement

| Requirement | File and page | Clause | Quote |
|---|---|---|---|
| `PATH-REGISTRATION-TURNOVER` | `order-2026-03-13-turnover-threshold.pdf`, p. 1 | Para 3 table | Turnover up to Rs. 1.5 crore |
| `PATH-STATE-TURNOVER` | `order-2026-03-13-turnover-threshold.pdf`, p. 1 | Para 3 table | Turnover above Rs. 1.5 crore and up to Rs. 50 crore |
| `PATH-CENTRAL-TURNOVER` | `order-2026-03-13-turnover-threshold.pdf`, p. 1 | Para 3 table | Turnover above 50 Cr |
| `PATH-STATE-CATERER` | `foscos-2026-04-02-kob-eligibility.pdf`, p. 7 | Caterer | Annual Turnover up to 50 Cr State License |
|  | `gazette-2026-03-10-licensing-amendment.pdf`, p. 4 | Reg. 1.2.1(4) | distributes foods including in any religious or social gathering, except a caterer |
|  | `regulations-compendium-2021-08-04.pdf`, p. 4 | Reg. 2.1.2(1) | Subject to Regulation 2.1.1, no person shall commence any food business unless he possesses a valid license |
| `PATH-STATE-GRAIN-MILLING` | `foscos-2026-04-02-kob-eligibility.pdf`, p. 2 | General manufacturing | All Grains, Cereals, Pulses Milling units without any limit on turnover threshold State License |
|  | `faq-2022-12-21-licensing.pdf`, p. 2 | Q13 | exclusively covered under the State License irrespective of their production capacity |
| `PATH-CENTRAL-SPECIAL-PRODUCTS` | `foscos-2026-04-02-kob-eligibility.pdf`, p. 3 | Food or Health Supplements and Nutraceuticals etc. | No restriction on turnover threshold Central License |
|  | `faq-2022-12-21-licensing.pdf`, p. 19 | Q125 | covered under the purview of Central License category |
| `PATH-CENTRAL-IMPORT-EXPORT` | `foscos-2026-04-02-kob-eligibility.pdf`, p. 6 | Importer | Import is an activity where articles of trade from a foreign source is brought into a domestic market in the course of trade |
|  | `foscos-2026-04-02-kob-eligibility.pdf`, p. 6 | Trader/Merchant - Exporter | No restriction on turnover threshold Central License |
|  | `faq-2022-12-21-licensing.pdf`, p. 13 | Q93 | all Importers need to obtain FSSAI Central License under Importer Category |
| `PATH-CENTRAL-OWN-PLATFORM` | `faq-2022-12-21-licensing.pdf`, p. 11 | Q80 | Yes, FBOs selling their products through their own e-Commerce platform are required to obtain FSSAI License under e-Commerce category also |
|  | `faq-2022-12-21-licensing.pdf`, p. 17 | Q117 | any person/Company who owns, operates, or manages a digital or electronic facility or platform for electronic commerce |
|  | `foscos-2026-04-02-kob-eligibility.pdf`, p. 6 | E-Commerce | facilitated through the internet. No restriction on turnover threshold Central License |
| `PATH-CENTRAL-MULTI-STATE-PREMISES` | `faq-2022-12-21-licensing.pdf`, p. 5 | Q31 | he is required to obtain a Central License for his Registered Office or Head Office in addition to the license/registration for each unit/premise |
|  | `foscos-2026-04-02-kob-eligibility.pdf`, p. 9 | Head Office/Registered Office | Food Business Operators having food business activities in two or more States/UTs have to declare one Head Office/Registered Office |
| `PATH-UNCLEAR-INTERSTATE-SUPPLY` | `foscos-2026-04-02-kob-eligibility.pdf`, p. 9 | Head Office/Registered Office | food business activities in two or more States/UTs |
|  | `faq-2022-12-21-licensing.pdf`, p. 5 | Q31 | food business premises located in two or more States |
| `ESC-SPECIAL-PREMISES` | `foscos-2026-04-02-kob-eligibility.pdf`, p. 8 | Railway Stations | Caterers/Restaurants/Canteens/Hawkers/Petty Retailers at the premises of Railway Stations |
|  | `foscos-2026-04-02-kob-eligibility.pdf`, p. 9 | Railway Stations | Central Registration [Railways] |
|  | `faq-2022-12-21-licensing.pdf`, p. 2 | Q9 | FSSAI license/Registration for food premises under Railways are issued by the Indian Railways Designated Officers/Registering Authorities |
| `ESC-EXISTING-LICENCE` | `regulations-compendium-2021-08-04.pdf`, p. 8 | Reg. 2.1.9(1) | shall inform the relevant Authority of any modifications or additions or changes in product category, layout, expansion, closure |
|  | `faq-2026-03-27-licensing-amendment.pdf`, p. 4 | Q13 | Any modification in the existing License/ Registration Certificate |
| `ESC-ACTIVITY-NOT-COVERED` | `foscos-2026-04-02-kob-eligibility.pdf`, p. 2 | General manufacturing | Repacking means packing of food product into different sizes |
|  | `foscos-2026-04-02-kob-eligibility.pdf`, p. 3 | General manufacturing, category 12 | Salts, spices, soups, sauces, salads and protein products |
|  | `foscos-2026-04-02-kob-eligibility.pdf`, p. 6 | Retailer | Retail is an activity where food products is procured from a manufacturer, distributor or wholesaler and sold to the ultimate end user |
| `DOC-REG-PHOTO` | `foscos-registration-documents.pdf`, p. 1 | Item 1 | 1. Photo |
| `DOC-REG-PHOTO-ID` | `foscos-registration-documents.pdf`, p. 1 | Item 2 | Government issued Photo ID such as AADHAAR, PAN, Voter ID etc. |
| `DOC-REG-ADDRESS-PROOF` | `foscos-registration-documents.pdf`, p. 1 | Item 3 | Proof of Address of Businesses activity (if address is other than as mentioned in Photo ID Card) |
| `DOC-REG-DECLARATION` | `regulations-compendium-2021-08-04.pdf`, p. 3 | Reg. 2.1.1(2) | provide a self attested declaration of adherence to these requirements with the application |
| `DOC-REG-PAN` | `order-2024-11-13-pan.pdf`, p. 1 | Para 1 | capturing of PAN has been made mandatory for applying new License |
| `DOC-REG-NO-PAN` | `order-2024-11-13-pan.pdf`, p. 1 | Para 2 | a declaration is required to be given for non-possession of PAN |
| `DOC-ALL-PERMISSIONS-DECLARATION` | `advisory-2024-04-12-proof-of-premises.pdf`, p. 2 | Para 3 | This responsibility shall be acknowledged through a self-declaration while applying for a license/registration |
| `COND-REG-WATER` | `regulations-compendium-2021-08-04.pdf`, p. 38 | Sch. 4 Part I, 6 | Continuous supply of potable water shall be ensured in the premises |
|  | `regulations-compendium-2021-08-04.pdf`, p. 40 | Sch. 4 Part I, A.8 | Water used for cleaning, washing and preparing food shall be potable in nature |
| `COND-REG-WASTE` | `regulations-compendium-2021-08-04.pdf`, p. 38 | Sch. 4 Part I, 11 | There should be efficient drainage system and there shall be adequate provisions for disposal of refuse |
|  | `regulations-compendium-2021-08-04.pdf`, p. 41 | Sch. 4 Part I, A.20 | Rubbish or garbage bin shall be with a tight cover |
| `COND-REG-INSECT-SCREENS` | `regulations-compendium-2021-08-04.pdf`, p. 38 | Sch. 4 Part I, 5 | Windows, doors and other openings shall be fitted with net or screen, as appropriate |
| `DOC-LIC-PERSONS-LIST` | `order-2021-03-19-kob-documents.pdf`, p. 2 | List A1, 1 (= B1, 1) | List of Directors/Partners/Proprietor/Executive Members of Society/Trust with full address and contact details with nomination of authorized signatory |
| `DOC-LIC-PHOTO-ID` | `order-2021-03-19-kob-documents.pdf`, p. 2 | List A1, 2 (= B1, 2) | Photo I.D and address proof issued by Government authority of Proprietor/ Partner/ Director(s)/Authorised Signatory |
| `DOC-LIC-PREMISES-PROOF` | `order-2021-03-19-kob-documents.pdf`, p. 2 | List A1, 3 (= B1, 3) | Proof of possession of premises. (Sale deed/ Rent agreement/ Electricity bill, etc.) |
| `DOC-LIC-PROPRIETORSHIP`, `-PARTNERSHIP`, `-COMPANY`, `-COOPERATIVE`, `-SOCIETY-OR-TRUST` | `order-2021-03-19-kob-documents.pdf`, p. 2 | List A1, 4 (= B1, 4) | Partnership Deed/Self Declaration for Proprietorship/Memorandum & Articles of Association towards the constitution of the firm/ Copy of certificate obtained under Coop Act - 1861/Multi State Coop Act - 2002 in case of Cooperatives |
| `DOC-LIC-FORM-IX` | `order-2021-03-19-kob-documents.pdf`, p. 2 | List A1, 5 (= B1, 5) | Form IX: Nomination of Person as per Clause 2.5 of FSS Rules, 2008 (Not applicable in case of Proprietor) |
| `DOC-LIC-PAN` | `order-2024-11-13-pan.pdf`, p. 1 | Para 1 | capturing of PAN has been made mandatory for applying new License |
| `DOC-LIC-SHARED-WORKSPACE` | `advisory-2024-04-12-shared-workspaces.pdf`, p. 1 | Para 2 | restricted to following Kind of Businesses [KoBs] only, where activities are limited to office-related functions or record-keeping tasks and not for any storage of food items |
| `DOC-LIC-LAYOUT-PLAN` | `order-2021-03-19-kob-documents.pdf`, p. 3 | List B1, 6 | Blueprint/layout plan of the processing unit showing the dimensions in metres/square metres and operation-wise area allocation |
| `DOC-LIC-UNIT-PHOTOS` | `order-2021-03-19-kob-documents.pdf`, p. 3 | List B1, 7 | Production unit photographs |
| `DOC-LIC-EQUIPMENT-LIST` | `order-2021-03-19-kob-documents.pdf`, p. 3 | List B1, 8 | Name and List of Equipments and Machinery along with the number, installed capacity and horse power used |
| `DOC-LIC-WATER-REPORT` | `order-2021-03-19-kob-documents.pdf`, p. 3 | List B1, 9 | Analysis report (Chemical & Bacteriological) of water to be used as ingredient in food |
|  | `order-2021-03-19-kob-documents.pdf`, p. 3 | List B1, 9 | if water is not being used as ingredient |
| `DOC-LIC-WATER-BILL` | `faq-2022-12-21-licensing.pdf`, p. 18 | Q121 | can enclose water supply bills for commercial use in place of the Water Test Report |
| `DOC-LIC-GROUNDWATER-NOC` | `order-2021-03-19-kob-documents.pdf`, p. 4 | List C, 1 | In case of extraction of ground water, NOC from CGWA |
|  | `faq-2022-12-21-licensing.pdf`, p. 12 | Q86 | If an FBO is extracting groundwater (located in over-exploited areas) |
| `DOC-LIC-RECALL-PLAN` | `order-2021-03-19-kob-documents.pdf`, p. 3 | List B1, 10 | Recall Plan |
|  | `order-2021-03-19-kob-documents.pdf`, p. 2 | List A2, Importer 2; Head Office/eCommerce 1 | Recall Pan |
| `DOC-LIC-RELABELLER-NOC` | `order-2021-03-19-kob-documents.pdf`, p. 3 | List B2, Relabellers and Repackers | #Relabellers shall upload NOC from Manufacturers against Sr. no. 6,7,8,9 of list B1 |
| `DOC-LIC-REPACKER-NOC` | `order-2021-03-19-kob-documents.pdf`, p. 3 | List B2, Relabellers and Repackers | #Repackers shall upload NOC from Manufacturers as a separate document |
|  | `faq-2022-12-21-licensing.pdf`, p. 18 | Q120 | he shall give an undertaking on his letterhead while applying for license |
| `DOC-LIC-MILK-SOURCE` | `order-2021-03-19-kob-documents.pdf`, p. 3 | List B2, Dairy Processing | Source or procurement plan for milk |
| `DOC-LIC-SUPPLEMENT-SPECIFICATION` | `order-2021-03-19-kob-documents.pdf`, p. 3 | List B2, Nutraceuticals | Product Specification (ingredients as per applicable Schedule) of each product |
| `DOC-LIC-IEC` | `order-2021-03-19-kob-documents.pdf`, p. 2 | List A2, Importer 1; Merchant Exporter 1 | Import Export Code (IEC) document issued by DGFT |
| `DOC-LIC-EXPORT-DECLARATION` | `order-2021-03-19-kob-documents.pdf`, p. 2 | List A2, Merchant Exporter 2 | Declaration that products meant for export only shall not be exposed for sale and consumption in domestic market |
| `DOC-LIC-OTHER` | `order-2021-03-19-kob-documents.pdf`, p. 4 | List C, 2 | Any document which is required by the licensing authority to ensure safety of food |
| `COND-LIC-WATER` | `regulations-compendium-2021-08-04.pdf`, p. 44 | Sch. 4 Part II, 4.1.1 | Only potable water, with appropriate facilities for its storage and distribution shall be used as an ingredient in processing and cooking |
|  | `regulations-compendium-2021-08-04.pdf`, p. 44 | Sch. 4 Part II, 4.1.2 | Water used for food handling, washing, should be of such quality |
| `COND-LIC-INSECT-SCREENS` | `regulations-compendium-2021-08-04.pdf`, p. 42 | Sch. 4 Part II, 2.5 | Windows, doors & all other openings to outside environment shall be well screened |
| `COND-LIC-WASTE` | `regulations-compendium-2021-08-04.pdf`, p. 46 | Sch. 4 Part II, 4.5.2 | Adequate drainage, waste disposal systems and facilities shall be provided |
|  | `regulations-compendium-2021-08-04.pdf`, p. 46 | Sch. 4 Part II, 4.5.3 | waste shall be kept in covered containers |
| `COND-LIC-SEPARATION` | `regulations-compendium-2021-08-04.pdf`, p. 22 | Sch. 2 Annexure 3, condition 10 | in any premises not effectively separated to the satisfaction of the licensing authority from any privy, urinal, sullage, drain or place of storage of foul and waste matter |
| `COND-LIC-RESIDENTIAL-ACCESS` | `regulations-compendium-2021-08-04.pdf`, p. 42 | Sch. 4 Part II, 1.3 | The manufacturing premise should not have direct access to any residential area |
| `COND-LIC-RESIDENTIAL-ACCESS-RELABELLER` | `regulations-compendium-2021-08-04.pdf`, p. 42 | Sch. 4 Part II, 1.3 | The manufacturing premise should not have direct access to any residential area |
|  | `faq-2022-12-21-licensing.pdf`, p. 12 | Q84 | Relabellers are deemed manufacturers and shall ensure all Schedule 4 conditions are laid down for manufacturers |
| `COND-LIC-TECHNICAL-PERSON` | `regulations-compendium-2021-08-04.pdf`, p. 22 | Sch. 2 Annexure 3, intro | All Food Business Operators shall ensure that the following conditions are complied with |
|  | `regulations-compendium-2021-08-04.pdf`, p. 22 | Sch. 2 Annexure 3, condition 4 | Employ at least one technical person to supervise the production process |
|  | `regulations-compendium-2021-08-04.pdf`, p. 22 | Sch. 2 Annexure 3, condition 4 | hotel management & catering technology |
| `COND-LIC-TECHNICAL-PERSON-OTHER` | `regulations-compendium-2021-08-04.pdf`, p. 22 | Sch. 2 Annexure 3, intro | All Food Business Operators shall ensure that the following conditions are complied with |
|  | `regulations-compendium-2021-08-04.pdf`, p. 22 | Sch. 2 Annexure 3, condition 4 | Employ at least one technical person to supervise the production process |
| `DOC-LIC-DECLARATION` | `regulations-compendium-2021-08-04.pdf`, p. 5 | Reg. 2.1.3 | it will be accompanied by a self-attested declaration in the format provided in the Annexure-1 and copies of documents mentioned in the Annexure 2 of Schedule-2 |
| `COND-LIC-OIL-LABORATORY` | `regulations-compendium-2021-08-04.pdf`, p. 23 | Sch. 2 Annexure 3, other condition 4 | No producer or manufacturer of vegetable oil, edible oil and their products shall be eligible for license under this Act, unless he has own laboratory facility for analytical testing of samples |
|  | `faq-2022-12-21-licensing.pdf`, p. 7 | Q49 | FBOs involved in manufacturing/processing of Oils shall have an in-house laboratory facility for analytical testing of products |
| `DOC-LIC-UNIT-LICENCES` | `faq-2022-12-21-licensing.pdf`, p. 5 | Q31 | A separate license or registration has to be obtained for each unit/premise depending upon that unit’s capacity or turnover |
|  | `faq-2022-12-21-licensing.pdf`, p. 5 | Q31 | if there is any food business activity conducted on Registered Office/Head Office premise, the same shall also be incorporated in Head Office License |

"Recall Pan" is how the 2021 order spells "Recall Plan" on page 2.

The condition rules cover a small part of Schedule 4, not all of it. This audit checked the ones we have, not whether the list is complete.
