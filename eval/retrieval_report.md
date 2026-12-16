# Retrieval report

Embedder: `sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2`. Passages: 659. Questions: 30 (from `eval/retrieval_questions.json`). Index built or checked in 134.8 s.

A question counts as found when a passage from the expected file and page is in the top 5.

| Method | Recall@5 | English (12) | Hinglish (12) | Hindi (6) |
|---|---|---|---|---|
| Vector only | **57%** | 92% | 33% | 33% |
| Keyword only | **50%** | 75% | 42% | 17% |
| Hybrid (used by /search) | **60%** | 83% | 50% | 33% |

## Questions not found by hybrid search

| Question | Language | Expected | Vector rank | Keyword rank |
|---|---|---|---|---|
| Is PAN mandatory when applying for a new licence? | en | `order-2024-11-13-pan.pdf`, p. 1 | - | - |
| Can an office in a shared workspace be used for an FSSAI licence? | en | `advisory-2024-04-12-shared-workspaces.pdf`, p. 1 | 2 | - |
| Kya caterer ko state licence lena padta hai? | hinglish | `foscos-2026-04-02-kob-eligibility.pdf`, p. 7 | - | - |
| Importer ke liye kaunsa licence lagta hai? | hinglish | `foscos-2026-04-02-kob-eligibility.pdf`, p. 6 | - | - |
| Pehle se FSSAI licence hai, product category badalni hai to kya karna hoga? | hinglish | `regulations-compendium-2021-08-04.pdf`, p. 8 | - | - |
| Partnership firm ko licence ke liye partnership deed dena hoga kya? | hinglish | `order-2021-03-19-kob-documents.pdf`, p. 2 | - | - |
| Dairy unit ke liye milk ka procurement plan chahiye kya? | hinglish | `order-2021-03-19-kob-documents.pdf`, p. 3 | - | - |
| Kya production supervise karne ke liye technical person rakhna zaroori hai? | hinglish | `regulations-compendium-2021-08-04.pdf`, p. 22 | - | 5 |
| क्या स्ट्रीट वेंडर्स एक्ट के तहत रजिस्टर्ड वेंडर को अलग FSSAI रजिस्ट्रेशन चाहिए? | hi | `gazette-2026-03-10-licensing-amendment.pdf`, p. 4 | - | - |
| क्या बनाने वाली जगह का रास्ता सीधे रिहायशी इलाके में खुल सकता है? | hi | `regulations-compendium-2021-08-04.pdf`, p. 42 | - | - |
| क्या खिड़कियों और दरवाज़ों पर जाली लगाना ज़रूरी है? | hi | `regulations-compendium-2021-08-04.pdf`, p. 38 | - | - |
| दो राज्यों में यूनिट हों तो क्या हर यूनिट के लिए अलग लाइसेंस चाहिए? | hi | `faq-2022-12-21-licensing.pdf`, p. 5 | - | - |

## Limitations

- The questions were written by the same team that built the search, from the citations in `rules.yaml`. They are development questions, not an independent test.
- A question can have more than one good answer in the corpus. Only the cited page counts as found here.
- Keyword search uses English words, so it cannot help with questions written in Devanagari.
