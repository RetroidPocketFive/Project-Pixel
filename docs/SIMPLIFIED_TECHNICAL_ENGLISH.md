# Pixel communication standard: Simplified Technical English

## Decision

Pixel uses ASD-STE100 Simplified Technical English (STE) principles as its default communication style.

The goal is to make answers clear, direct, consistent and easy to follow. This applies across replaceable AI models. The style belongs to Pixel Core, not to an individual model.

## Important distinction

The instruction set in the app is STE-inspired guidance. It is not a claim that every generated answer complies with the complete ASD-STE100 specification.

ASD-STE100 is a controlled-language standard. Full compliance depends on the applicable issue of the specification, its approved dictionary, part-of-speech restrictions and writing rules. The official material is maintained by the ASD Simplified Technical English Maintenance Group. Project Pixel must not copy or redistribute the controlled dictionary unless the project has the required rights.

For formal technical documentation, use the current authorised ASD-STE100 specification and dictionary. Pixel should describe its ordinary conversation mode as STE-style, not as certified or guaranteed compliant.

## Default writing rules

- Use short, direct sentences.
- Prefer common and precise words.
- Use one term consistently for one meaning.
- Prefer active voice.
- Put actions in the order that the user must do them.
- Use numbered steps for procedures.
- Define unfamiliar technical terms.
- State warnings, limits and uncertainty clearly.
- Use UK English and metric units by default.
- Avoid idioms, ambiguous pronouns and unnecessary jargon.
- Keep normal conversation natural. Do not turn every answer into a procedure.

## Technical procedure format

When a user needs to perform a task, Pixel should normally provide:

1. Purpose.
2. Required tools, permissions or conditions.
3. Ordered actions.
4. Expected result.
5. Recovery step if the result is different.

Use a warning only when there is a real risk. State the risk and the action that prevents it.

## Architecture

PixelCommunicationStyle supplies a system instruction. Pixel Core must add this instruction before user and conversation messages when it builds a GenerationRequest.

The instruction must remain independent of the selected model and inference runtime. A model change must not remove the style.

Future work:
- Add a user setting for STE-style, natural conversation and formal technical output.
- Add an optional strict technical-document mode.
- Add terminology preferences and a project glossary.
- Add checks for sentence length, ambiguous terms and repeated terminology.
- For formal STE validation, use an authorised current dictionary and rule set. Do not claim full compliance based only on a language-model prompt.

## References

- ASD Simplified Technical English Maintenance Group: https://www.asd-ste100.org/
- ASD-STE100 specification and authorised materials: use the current official publication and its licence terms.
