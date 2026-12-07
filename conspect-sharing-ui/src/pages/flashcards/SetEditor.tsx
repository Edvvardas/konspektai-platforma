import { useEffect, useRef, useState, type FormEvent, type KeyboardEvent } from 'react';
import { Link as RouterLink, useNavigate, useParams } from 'react-router-dom';
import { Box, Button, Card, CardContent, Checkbox, FormControlLabel, IconButton, Link, Snackbar, Stack, TextField, Tooltip, Typography } from '@mui/material';
import StyleRounded from '@mui/icons-material/StyleRounded';
import SchoolRounded from '@mui/icons-material/SchoolRounded';
import AddRounded from '@mui/icons-material/AddRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import EditRounded from '@mui/icons-material/EditRounded';
import PublishRounded from '@mui/icons-material/PublishRounded';
import { api, formJson } from '../../api';
import { PageLoader } from '../../auth';
import { useConfirm } from '../../confirm';
import { useFlash } from '../../flash';
import { tid } from '../../format';
import { errorMessage, useApi } from '../../useApi';
import type { CatalogTree, Flashcard, SetResponse } from '../../types';
import CatalogSelects from '../../components/CatalogSelects';
import ErrorView from '../../components/ErrorView';
import PageHeader from '../../components/PageHeader';
import StatusChip from '../../components/StatusChip';

const UNDO_MS = 5000;

export default function SetEditor() {
  const { id } = useParams();
  const { data, error, reload } = useApi<SetResponse>(`/api/flashcards/${id}`);
  const { data: tree } = useApi<CatalogTree>('/api/catalog/tree');
  const flash = useFlash();
  const confirm = useConfirm();
  const navigate = useNavigate();
  const questionRef = useRef<HTMLInputElement | HTMLTextAreaElement | null>(null);
  const answerRef = useRef<HTMLInputElement | HTMLTextAreaElement | null>(null);
  // Kortelės, pašalintos, bet dar neištrintos serveryje (galima anuliuoti).
  const [pending, setPending] = useState<Record<string, Flashcard>>({});
  const timers = useRef<Record<string, ReturnType<typeof setTimeout>>>({});
  const [undoVisible, setUndoVisible] = useState(false);
  // Kortelės siunčiamos eilės tvarka: kiekvienas pateikimas – viena kortelė, be dublikatų ir praradimų.
  const [saving, setSaving] = useState(false);
  const postQueue = useRef<Promise<void>>(Promise.resolve());
  const inFlight = useRef(0);

  const act = async (action: () => Promise<{ message: string }>) => {
    try {
      flash.success((await action()).message);
      await reload();
      return true;
    } catch (e) {
      flash.error(errorMessage(e));
      return false;
    }
  };

  const commitDelete = async (cardId: string, quiet = false) => {
    clearTimeout(timers.current[cardId]);
    delete timers.current[cardId];
    try {
      await api(`/api/flashcards/${id}/cards/${cardId}`, { method: 'DELETE' });
      if (!quiet) await reload();
    } catch (e) {
      if (!quiet) flash.error(errorMessage(e));
    } finally {
      setPending((p) => { const next = { ...p }; delete next[cardId]; return next; });
    }
  };

  // Atšaukti negalima po to, kai komponentas uždaromas – tada ištrinama iš karto.
  const pendingRef = useRef(pending);
  pendingRef.current = pending;
  useEffect(() => () => {
    Object.keys(pendingRef.current).forEach((cardId) => { void commitDelete(cardId, true); });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  if (error) return <ErrorView error={error} />;
  if (!data || !tree) return <PageLoader />;
  const { set, path } = data;
  const m = set.material;
  const visibleCards = set.cards.filter((c) => !pending[c.id]);

  const postCard = async (question: string, answer: string) => {
    let posted = false;
    try {
      const result = await api<{ message: string }>(`/api/flashcards/${id}/cards`, { body: { question, answer } });
      posted = true;
      flash.success(result.message);
      await reload();
    } catch (err) {
      flash.error(errorMessage(err));
      // Atkuriame tekstą tik tada, jei kortelė neįrašyta ir laukai dar tušti (neperrašome naujo vedimo).
      if (!posted) {
        if (questionRef.current && !questionRef.current.value) questionRef.current.value = question;
        if (answerRef.current && !answerRef.current.value) answerRef.current.value = answer;
      }
    } finally {
      inFlight.current -= 1;
      setSaving(inFlight.current > 0);
    }
  };

  const addCard = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const form = e.currentTarget;
    const fd = new FormData(form);
    const question = String(fd.get('question') ?? '');
    const answer = String(fd.get('answer') ?? '');
    // Laukus išvalome ir fokusą perkeliame iš karto, dar prieš užklausą.
    form.reset();
    questionRef.current?.focus();
    inFlight.current += 1;
    setSaving(true);
    postQueue.current = postQueue.current.then(() => postCard(question, answer));
  };

  // Enter atsakyme – išsaugo; Shift+Enter – nauja eilutė; Ctrl+Enter – išsaugo iš bet kur.
  const onAnswerKey = (e: KeyboardEvent<HTMLElement>) => {
    if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
      e.preventDefault();
      e.currentTarget.closest('form')?.requestSubmit();
    }
  };

  const onFormKey = (e: KeyboardEvent<HTMLFormElement>) => {
    if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) {
      e.preventDefault();
      e.currentTarget.requestSubmit();
    }
  };

  const scheduleDelete = (card: Flashcard) => {
    setPending((p) => ({ ...p, [card.id]: card }));
    setUndoVisible(true);
    timers.current[card.id] = setTimeout(() => { void commitDelete(card.id); }, UNDO_MS);
  };

  // Anuliuojama paskutinė laukiančių trynimų kortelė; kiekvienas trynimas turi savo laikmatį.
  const undoDelete = () => {
    const ids = Object.keys(pendingRef.current);
    const cardId = ids[ids.length - 1];
    if (!cardId) { setUndoVisible(false); return; }
    clearTimeout(timers.current[cardId]);
    delete timers.current[cardId];
    setPending((p) => { const next = { ...p }; delete next[cardId]; return next; });
    setUndoVisible(ids.length > 1);
  };

  const publish = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    try {
      const result = await api<{ message: string }>(`/api/flashcards/${id}/publish`, { body: formJson(e.currentTarget, ['rightsConfirmed']) });
      flash.success(result.message, `/materials/${id}`);
      navigate(`/materials/${id}`);
    } catch (err) {
      flash.error(errorMessage(err));
    }
  };

  const removeSet = async () => {
    if (!(await confirm('Ar tikrai ištrinti šį rinkinį?', { confirmLabel: 'Ištrinti' }))) return;
    try {
      const result = await api<{ message: string }>(`/api/flashcards/${id}`, { method: 'DELETE' });
      flash.success(result.message, '/flashcards');
      navigate('/flashcards');
    } catch (err) {
      flash.error(errorMessage(err));
    }
  };

  return (
    <>
      <PageHeader title={m.title} testId="set-heading" icon={<StyleRounded />} chip={<StatusChip status={m.status} label={data.statusLabel} />}
                  subtitle={set.sourceNoteId && (
                    <>Sukurta iš konspekto: <Link component={RouterLink} to={`/notes/${set.sourceNoteId}`}>{set.sourceTitle}</Link></>
                  )}
                  actions={set.cards.length > 0 && (
                    <Button component={RouterLink} to={`/flashcards/${id}/study`} variant="contained" color="secondary"
                            startIcon={<SchoolRounded />} data-testid="study">Kartoti korteles</Button>
                  )} />
      <Box sx={{ display: 'grid', gap: 3, gridTemplateColumns: { xs: '1fr', md: 'minmax(0, 2fr) minmax(280px, 1fr)' }, alignItems: 'start' }}>
        <Stack spacing={2}>
          <Card variant="outlined" sx={{ borderStyle: 'dashed' }}>
            <CardContent>
              <Stack component="form" onSubmit={addCard} onKeyDown={onFormKey} spacing={1.5}>
                <Stack direction="row" sx={{ alignItems: 'center', justifyContent: 'space-between' }}>
                  <Typography variant="h5">Nauja kortelė</Typography>
                  <Typography variant="caption" color="text.secondary">Enter – išsaugoti · Shift+Enter – nauja eilutė</Typography>
                </Stack>
                <TextField name="question" label="Klausimas" multiline minRows={1} autoFocus
                           inputRef={questionRef} slotProps={{ htmlInput: tid('new-question', { maxLength: 5000 }) }} />
                <TextField name="answer" label="Atsakymas" multiline minRows={1} onKeyDown={onAnswerKey} inputRef={answerRef}
                           slotProps={{ htmlInput: tid('new-answer', { maxLength: 5000 }) }} />
                <Box><Button type="submit" variant="contained" startIcon={<AddRounded />} disabled={saving} data-testid="add-card">Pridėti kortelę</Button></Box>
              </Stack>
            </CardContent>
          </Card>
          {visibleCards.map((c, i) => (
            <CardEditor key={c.id} card={c} index={i}
                        onSave={(q, a) => act(() => api(`/api/flashcards/${id}/cards/${c.id}`, { method: 'PUT', body: { question: q, answer: a } }))}
                        onDelete={() => scheduleDelete(c)} />
          ))}
        </Stack>
        <Stack spacing={3}>
          {m.status === 'DRAFT' && (
            <Card>
              <CardContent>
                <Typography variant="h5" sx={{ mb: 2 }}>Paskelbti rinkinį</Typography>
                <Stack component="form" onSubmit={publish} spacing={2}>
                  <TextField name="title" label="Pavadinimas" defaultValue={m.title} slotProps={{ htmlInput: { maxLength: 200 } }} />
                  <TextField name="description" label="Aprašymas" multiline minRows={2} defaultValue={m.description ?? ''} />
                  <CatalogSelects tree={tree} emptyLabel="— pasirinkite —" columns={1} initial={{
                    universityId: path?.universityId, programId: path?.programId, subjectId: path?.subjectId, topicId: m.topicId, typeId: m.typeId,
                  }} />
                  <FormControlLabel label="Patvirtinu, kad turiu teisę dalintis šiuo turiniu."
                                    control={<Checkbox name="rightsConfirmed" value="true" slotProps={{ input: tid('publish-rights') }} />} />
                  <Button type="submit" variant="contained" startIcon={<PublishRounded />} data-testid="publish-submit">Paskelbti</Button>
                </Stack>
              </CardContent>
            </Card>
          )}
          <Box><Button color="error" onClick={removeSet}>Ištrinti rinkinį</Button></Box>
        </Stack>
      </Box>
      <Snackbar open={undoVisible} autoHideDuration={UNDO_MS} onClose={() => setUndoVisible(false)}
                message="Kortelė pašalinta" data-testid="card-undo-toast"
                action={<Button color="secondary" size="small" onClick={undoDelete} data-testid="card-undo">Atšaukti</Button>} />
    </>
  );
}

/** Kortelė rodoma kaip tekstas; paspaudus – redaguojama vietoje. */
function CardEditor({ card, index, onSave, onDelete }: {
  card: Flashcard; index: number; onSave: (q: string, a: string) => Promise<boolean>; onDelete: () => void;
}) {
  const [editing, setEditing] = useState(false);
  const [question, setQuestion] = useState(card.question);
  const [answer, setAnswer] = useState(card.answer);

  const startEdit = () => {
    setQuestion(card.question);
    setAnswer(card.answer);
    setEditing(true);
  };

  const save = async () => {
    if (question === card.question && answer === card.answer) { setEditing(false); return; }
    if (await onSave(question, answer)) setEditing(false);
  };

  const onKey = (e: KeyboardEvent<HTMLDivElement>) => {
    if (e.key === 'Escape') setEditing(false);
    if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) { e.preventDefault(); void save(); }
  };

  if (!editing) {
    return (
      <Card data-testid="card" variant="outlined">
        <CardContent sx={{ display: 'flex', gap: 2, alignItems: 'flex-start', cursor: 'text' }} onClick={startEdit}>
          <Box sx={{ flexGrow: 1, minWidth: 0 }}>
            <Typography variant="overline" color="text.secondary">Kortelė #{index + 1}</Typography>
            <Typography sx={{ whiteSpace: 'pre-wrap', fontWeight: 600 }}>{card.question}</Typography>
            <Typography sx={{ whiteSpace: 'pre-wrap', color: 'text.secondary', mt: 0.5 }}>{card.answer}</Typography>
          </Box>
          <Stack direction="row" spacing={0.5} onClick={(e) => e.stopPropagation()}>
            <Tooltip title="Redaguoti"><IconButton size="small" onClick={startEdit} aria-label="Redaguoti kortelę"><EditRounded fontSize="small" /></IconButton></Tooltip>
            <Tooltip title="Pašalinti"><IconButton size="small" color="error" onClick={onDelete} aria-label="Pašalinti kortelę" data-testid="card-delete">
              <DeleteOutlineRounded fontSize="small" /></IconButton></Tooltip>
          </Stack>
        </CardContent>
      </Card>
    );
  }

  return (
    <Card data-testid="card" variant="outlined" sx={{ borderColor: 'primary.main' }}>
      <CardContent>
        <Typography variant="overline" color="text.secondary">Kortelė #{index + 1}</Typography>
        <Stack spacing={2} sx={{ mt: 1 }} onKeyDown={onKey}>
          <TextField label="Klausimas" multiline autoFocus value={question} onChange={(e) => setQuestion(e.target.value)} />
          <TextField label="Atsakymas" multiline value={answer} onChange={(e) => setAnswer(e.target.value)} />
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <Button variant="contained" onClick={save}>Išsaugoti</Button>
            <Button onClick={() => setEditing(false)}>Atšaukti</Button>
            <Typography variant="caption" color="text.secondary" sx={{ ml: 'auto' }}>Ctrl+Enter – išsaugoti · Esc – atšaukti</Typography>
          </Stack>
        </Stack>
      </CardContent>
    </Card>
  );
}
