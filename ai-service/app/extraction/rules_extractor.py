"""A fixed list of Hindi, Hinglish and English phrases. No model and no key, so it works offline and in tests.

It only finds what it is sure of. Anything unclear stays null, and the orchestrator asks the user.
"""

import re

from . import amounts
from .facts import Fact, checked, fields

NAME = "rules-v1"
CONFIDENCE = 0.9

# A full stop or comma ends a clause, except inside a number such as 1.8 or 1,20,00,000
CLAUSE_END = re.compile(r"(?<!\d)[.,]|[.,](?!\d)|[?!।;]")
NEGATION = re.compile(r"\b(nahi|nahin|nhi|na|no|not|never|koi nahi)\b|नहीं|नही|ना\b", re.IGNORECASE)
TURNOVER = re.compile(r"turnover|turn over|bikri|sale|sales|kamai|kamaata|kamata|income|revenue|टर्नओवर|बिक्री|कमाई|सालाना",
                      re.IGNORECASE)


def has(pattern: str, text: str) -> bool:
    return re.search(pattern, text, re.IGNORECASE) is not None


# Activity: words that name it. "Making" words are needed for products, so "mithai bechta hoon" is not manufacturing.
MAKING = r"\b(bana|banata|banati|banate|banaate|bnata|make|making|manufactur\w*)\b|बनाता|बनाती|बनाते"
PRODUCTS = r"namkeen|mithai|sweets?|achaar|achar|pickles?|papad|bakery|biscuits?|cakes?|snacks?|masala|spices?|नमकीन|मिठाई|अचार|पापड़"
ACTIVITIES = [
    ("grain_milling", r"chakki|flour mill|aata pees\w*|atta pees\w*|आटा चक्की|चक्की"),
    ("repacking", r"repack\w*|re-pack\w*|pack kar\w*|रीपैक"),
    ("relabelling", r"apne (brand|label)|own (brand|label)|banwa\w*|बनवा"),
    ("dairy", r"paneer|dairy|doodh|ghee|khoya|पनीर|डेयरी|दूध"),
    ("vegetable_oil", r"\boil mill\b|tel (nikal|bana)\w*|kachi ghani|तेल"),
    ("catering", r"catering|caterer|shaadi\w* (mein|me) khana|शादी|केटरिंग"),
    ("restaurant", r"restaurant|restaurent|\bcafe\b|cloud kitchen|रेस्टोरेंट"),
    ("food_vending", r"\bdhaba\b|food (stall|truck|cart)|tiffin|dabba|ढाबा|टिफिन"),
    ("snack_shop", r"chai (ki|ka) (dukaan|dukan|stall|tapri)|tea stall|चाय की दुकान"),
    ("import", r"\bimport\w*|videsh se mangwa\w*|इम्पोर्ट"),
    ("retail", r"kirana|grocery|general store|retail|किराना"),
]
PLACES = [("railway_station", r"railway station|station par|platform par|platform pe|रेलवे स्टेशन"),
          ("airport_or_seaport", r"airport|seaport|एयरपोर्ट")]
FORMS = [("partnership", r"partnership|partner|साझेदारी|पार्टनरशिप"),
         ("company", r"\bcompany\b|pvt\.? ltd|private limited|कंपनी"),
         ("cooperative", r"cooperative|co-operative|sahkari|सहकारी"),
         ("society_or_trust", r"\btrust\b|society|ट्रस्ट"),
         ("proprietorship", r"akela|akele|main hi (maalik|malik)|sole proprietor|proprietor|अकेला|अकेले")]
WATER = [("groundwater", r"borewell|bore well|boring|hand ?pump|बोरवेल"),
         ("municipal", r"nagar nigam|municipal|nal ka paani|corporation (ka|ki) (paani|supply)|नगर निगम")]
BOOLEANS = {
    "has_existing_fssai_licence": r"pehle se\b.*\b(licen[cs]e|registration|fssai)|already have .*(licen[cs]e|registration)|"
                                  r"(licen[cs]e|registration) (pehle se|already)|पहले से .*(लाइसेंस|रजिस्ट्रेशन)",
    "sells_on_own_platform": r"apni (website|site|app)|apna (app|website)|own (website|app|site)|मेरी वेबसाइट|अपनी वेबसाइट",
    "supplies_other_states": r"(dusre|doosre|dusri|other|bahar ke) (state|states|rajya|rajyon)|other states|दूसरे राज्य",
    "premises_in_multiple_states": r"\b(do|teen|2|3|two|three)\b (state|states|rajyon|rajya)\b.*\b(kitchen|dukaan|dukan|unit|"
                                   r"factory|branch\w*)|\b(kitchen|dukaan|unit|factory|branch\w*)\b.*\b(do|teen|2|3|two|three) "
                                   r"(state|states|rajyon|rajya)\b",
    "has_pan": r"\bpan\b( card)?|पैन",
    "uses_water_as_ingredient": r"paani (milate|daalte|dalte)|water as (an )?ingredient|पानी मिलाते",
}


def clauses(text: str) -> list[str]:
    return [part.strip() for part in CLAUSE_END.split(text) if part.strip()]


class RulesExtractor:
    name = NAME

    def extract(self, text: str, wanted: list[str]) -> list[Fact]:
        found: dict[str, tuple[object, str]] = {}
        parts = clauses(text)

        for part in parts:
            said = amounts.find(part)
            if said and TURNOVER.search(part) and "annual_turnover" not in found:
                found["annual_turnover"] = (said[0][0], part)

            activities = [key for key, pattern in ACTIVITIES if has(pattern, part)]
            if has(PRODUCTS, part) and has(MAKING, part):
                activities.append("general_manufacturing")
            if activities and not NEGATION.search(part):
                previous = found.get("activities", ([], ""))
                found["activities"] = (sorted(set(previous[0]) | set(activities)), part if not previous[1] else previous[1])

            for field, options in (("premises_location", PLACES), ("legal_form", FORMS), ("water_source", WATER)):
                for value, pattern in options:
                    if has(pattern, part) and field not in found and not NEGATION.search(part):
                        found[field] = (value, part)

            for field, pattern in BOOLEANS.items():
                if has(pattern, part) and field not in found:
                    found[field] = (not NEGATION.search(part), part)

        catalogue = fields()
        return [checked(catalogue[name], *(found[name][0], CONFIDENCE, found[name][1]), text) if name in found
                else Fact.unknown(name) for name in wanted]
