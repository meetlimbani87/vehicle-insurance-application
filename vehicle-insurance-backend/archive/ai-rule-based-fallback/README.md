# Archived: rule-based / hard-coded AI fallback code

These are verbatim copies (saved as `.txt` so they are NOT compiled) of the AI service classes
as they were **before** the fallback logic was removed. They contain the regex parsers, keyword
rules and hard-coded sample data (default coverages, exclusions, repair costs, fraud scores,
surveyor questions, fake vision points) that used to stand in for the AI.

The live code now sends everything to OpenAI and reports an error when the AI is unavailable.
Restore anything you need from here (e.g. as an optional offline mode) by copying the relevant
methods back into the matching class.
