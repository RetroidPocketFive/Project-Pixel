# Pixel Knowledge and Pixel Kitchen

## Pixel Knowledge

Users can deliberately add PDFs, office documents, text files, images and other supported reference material.

### Import pipeline

1. User chooses a file or folder using Android's supported document picker.
2. Pixel records the file name, type, size and source location.
3. Extract embedded text where available.
4. Run OCR on scanned/image-only pages when needed.
5. Split content into searchable sections while retaining page and heading metadata.
6. Build a local search index.
7. Retrieve relevant passages when answering.
8. Show source document and page/section with answers.

Do not claim a document was fully read if parsing or OCR failed. Show warnings for unreadable pages, tables, handwriting or uncertain extraction.

### User controls

- Add, pause indexing, re-index and remove a source.
- Exclude selected documents.
- View what is indexed.
- Export or back up the index safely.
- Keep uploaded knowledge separate from Android device data.
- Keep processing local by default; ask before using any remote processing service.

## Pixel Kitchen

Pixel Kitchen is a feature inside Pixel, not a separate app.

Example requests:
- Find a chicken curry in my cookbooks.
- Show recipes with mushrooms and rice.
- Find a recipe taking less than 30 minutes.
- Scale this recipe from two servings to four.
- Guide me through the recipe one step at a time.
- Set a timer for the next cooking step.

### Recipe record

Store structured fields where extraction supports them:
- title;
- cookbook/document;
- page number;
- ingredients and quantities;
- servings;
- preparation and cooking time;
- equipment;
- ordered method steps;
- notes and source confidence.

### Cooking guidance

- Preserve the original recipe and clearly label suggested adaptations.
- Do not silently change ingredient quantities.
- Ask about missing or ambiguous units.
- Use timers with explicit durations.
- Let the user repeat a step or move backwards.
- Cite the cookbook and page where possible.
- For food safety, avoid inventing safe cooking temperatures or times; use reliable, current guidance when needed.

### Copyright consideration

Personal document indexing is a technical feature, but sharing or redistributing extracted cookbook text may raise copyright issues. Prefer answering the user's specific questions, giving concise relevant excerpts and source references rather than reproducing entire books or large portions.
