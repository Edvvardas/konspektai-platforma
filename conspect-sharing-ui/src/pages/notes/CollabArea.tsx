import { memo, useEffect, useRef, useState, type KeyboardEvent } from 'react';
import {
  Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, Divider, IconButton, Paper, Stack, TextField,
  ToggleButton, Tooltip, Typography,
} from '@mui/material';
import FormatBoldRounded from '@mui/icons-material/FormatBoldRounded';
import FormatItalicRounded from '@mui/icons-material/FormatItalicRounded';
import TitleRounded from '@mui/icons-material/TitleRounded';
import FormatListBulletedRounded from '@mui/icons-material/FormatListBulletedRounded';
import CodeRounded from '@mui/icons-material/CodeRounded';
import VisibilityRounded from '@mui/icons-material/VisibilityRounded';
import StyleRounded from '@mui/icons-material/StyleRounded';
import CloudDoneRounded from '@mui/icons-material/CloudDoneRounded';
import CloudSyncRounded from '@mui/icons-material/CloudSyncRounded';
import CloudOffRounded from '@mui/icons-material/CloudOffRounded';
import BlockRounded from '@mui/icons-material/BlockRounded';
import { api } from '../../api';
import { tid } from '../../format';
import { errorMessage } from '../../useApi';
import SelectField from '../../components/SelectField';
import { CollabClient, type CollabStatus } from './collab';

const STATUS_TEXT: Record<CollabStatus, string> = {
  connecting: 'Jungiamasi…',
  saving: 'Saugoma…',
  saved: 'Visi pakeitimai išsaugoti',
  offline: 'Ryšys nutrūko – jungiamasi iš naujo…',
  revoked: 'Jūsų redagavimo teisė atšaukta.',
  error: 'Klaida',
};

const STATUS_ICON: Record<CollabStatus, JSX_Icon> = {
  connecting: CloudSyncRounded, saving: CloudSyncRounded, saved: CloudDoneRounded, offline: CloudOffRounded,
  revoked: BlockRounded, error: CloudOffRounded,
};
type JSX_Icon = typeof CloudDoneRounded;

/** Markdown redaktorius, sujungtas su bendro redagavimo kanalu. */
function CollabArea({ noteId, initial, title, editable }: { noteId: string; initial: string; title: string; editable: boolean }) {
  const areaRef = useRef<HTMLTextAreaElement>(null);
  const [status, setStatus] = useState<CollabStatus>('connecting');
  const [errorText, setErrorText] = useState<string | undefined>();
  const [presence, setPresence] = useState<string[]>([]);
  const [preview, setPreview] = useState<string | null>(null);
  const openCardRef = useRef<(() => void) | null>(null);

  const onAreaKey = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    // Ctrl+Shift+K – iš pažymėto teksto sukurti mokymosi kortelę.
    if (e.ctrlKey && e.shiftKey && e.key.toLowerCase() === 'k') {
      e.preventDefault();
      openCardRef.current?.();
    }
  };

  useEffect(() => {
    const area = areaRef.current;
    // Skaitymo režime (pvz., administratorius) bendro redagavimo kanalo neatidarome.
    if (!area || !editable) return undefined;
    const client = new CollabClient(noteId, area, {
      status: (s, message) => { setStatus(s); setErrorText(message); },
      presence: setPresence,
    });
    return () => client.dispose();
  }, [noteId, editable]);

  const format = (kind: string) => {
    const area = areaRef.current;
    if (!area || area.disabled) return;
    const { selectionStart: start, selectionEnd: end, value } = area;
    if (kind === 'heading' || kind === 'list') {
      const lineStart = value.lastIndexOf('\n', start - 1) + 1;
      area.setRangeText(kind === 'heading' ? '## ' : '- ', lineStart, lineStart, 'end');
    } else {
      const wrap = kind === 'bold' ? '**' : kind === 'italic' ? '_' : '`';
      area.setRangeText(wrap + (value.substring(start, end) || 'tekstas') + wrap, start, end, 'select');
    }
    area.focus();
    area.dispatchEvent(new Event('input'));
  };

  const togglePreview = async () => {
    if (preview !== null) {
      setPreview(null);
      return;
    }
    try {
      const { html } = await api<{ html: string }>(`/api/notes/${noteId}/preview`);
      setPreview(html);
    } catch {
      setPreview('<p>Peržiūra nepasiekiama.</p>');
    }
  };

  const StatusIcon = STATUS_ICON[status];
  const statusColor = status === 'saved' ? 'success.main' : status === 'revoked' || status === 'error' || status === 'offline' ? 'error.main' : 'text.secondary';

  return (
    <Paper variant="outlined" sx={{ overflow: 'hidden' }}>
      <Stack direction="row" spacing={0.5} sx={{ px: 1.5, py: 1, alignItems: 'center', flexWrap: 'wrap', bgcolor: 'action.hover' }}>
        {editable && [
          ['heading', 'Antraštė', <TitleRounded key="h" />], ['bold', 'Paryškinti', <FormatBoldRounded key="b" />],
          ['italic', 'Kursyvas', <FormatItalicRounded key="i" />], ['list', 'Sąrašas', <FormatListBulletedRounded key="l" />],
          ['code', 'Kodas', <CodeRounded key="c" />],
        ].map(([kind, label, icon]) => (
          <Tooltip key={kind as string} title={label as string}>
            <span><IconButton size="small" onClick={() => format(kind as string)} disabled={preview !== null}>{icon}</IconButton></span>
          </Tooltip>
        ))}
        {editable && <Divider orientation="vertical" flexItem sx={{ mx: 0.5 }} />}
        <ToggleButton value="preview" size="small" selected={preview !== null} onChange={togglePreview}
                      data-testid="preview-toggle" sx={{ border: 0, gap: 0.5, px: 1 }}>
          <VisibilityRounded fontSize="small" /> {preview !== null ? 'Redaguoti' : 'Peržiūra'}
        </ToggleButton>
        {editable && <CardFromSelection noteId={noteId} areaRef={areaRef} defaultSetTitle={title} openRef={openCardRef} />}
        <Box sx={{ flexGrow: 1 }} />
        {editable ? (
          <Chip size="small" variant="outlined" icon={<StatusIcon />} data-testid="save-status"
                sx={{ color: statusColor, borderColor: statusColor }}
                label={status === 'error' && errorText ? errorText : STATUS_TEXT[status]} />
        ) : (
          <Chip size="small" variant="outlined" icon={<VisibilityRounded />} data-testid="read-only-status"
                label="Tik skaitymui" />
        )}
      </Stack>
      <Box component="textarea" ref={areaRef} defaultValue={initial} spellCheck data-testid="note-content"
           readOnly={!editable} onKeyDown={onAreaKey}
           aria-label="Konspekto turinys"
           sx={{
             display: preview !== null ? 'none' : 'block', width: '100%', minHeight: '58vh', resize: 'vertical', border: 0,
             outline: 0, p: 3, font: '15px/1.7 "JetBrains Mono", ui-monospace, Consolas, monospace', color: 'text.primary',
             bgcolor: 'background.paper', '&:disabled': { opacity: 0.7 },
           }} />
      {preview !== null && (
        <Box className="markdown" data-testid="note-preview" sx={{ p: 3, minHeight: '58vh' }} dangerouslySetInnerHTML={{ __html: preview }} />
      )}
      <Stack direction="row" spacing={1} sx={{ px: 2, py: 1.25, borderTop: 1, borderColor: 'divider', alignItems: 'center', flexWrap: 'wrap' }}>
        <Typography variant="body2" color="text.secondary">Dabar redaguoja:</Typography>
        <Box data-testid="presence" sx={{ display: 'flex', gap: 0.5, flexWrap: 'wrap' }}>
          {presence.map((name, i) => <Chip key={`${name}-${i}`} size="small" color="primary" variant="outlined" label={name} />)}
        </Box>
      </Stack>
    </Paper>
  );
}

export default memo(CollabArea, (a, b) => a.noteId === b.noteId && a.editable === b.editable);

/** Kortelė iš pažymėto konspekto fragmento (PA11). */
function CardFromSelection({ noteId, areaRef, defaultSetTitle, openRef }: {
  noteId: string; areaRef: React.RefObject<HTMLTextAreaElement | null>; defaultSetTitle: string;
  openRef: React.RefObject<(() => void) | null>;
}) {
  const [open, setOpen] = useState(false);
  const [sets, setSets] = useState<{ id: string; title: string }[]>([]);
  const [setId, setSetId] = useState('');
  const [newSet, setNewSet] = useState(defaultSetTitle);
  const [question, setQuestion] = useState('');
  const [answer, setAnswer] = useState('');
  const [result, setResult] = useState<{ ok: boolean; text: string } | null>(null);

  const openDialog = async () => {
    const area = areaRef.current;
    setAnswer(area ? area.value.substring(area.selectionStart, area.selectionEnd).trim() : '');
    setQuestion('');
    setResult(null);
    try {
      setSets(await api<{ id: string; title: string }[]>('/api/flashcards'));
    } catch {
      setSets([]);
    }
    setOpen(true);
  };

  useEffect(() => {
    openRef.current = openDialog;
  });

  const save = async () => {
    try {
      const response = await api<{ ok: boolean; setId: string }>('/api/flashcards/cards', {
        body: { setId: setId || null, newSetTitle: newSet, sourceNoteId: noteId, question, answer },
      });
      if (!setId) {
        setSets((s) => [...s, { id: response.setId, title: newSet || 'Kortelės' }]);
        setSetId(response.setId);
      }
      setQuestion('');
      setResult({ ok: true, text: 'Kortelė sukurta.' });
    } catch (e) {
      setResult({ ok: false, text: errorMessage(e) });
    }
  };

  return (
    <>
      <Tooltip title="Sparčiasis klavišas: Ctrl+Shift+K">
        <Button size="small" color="inherit" startIcon={<StyleRounded />} onClick={openDialog} data-testid="card-from-selection">
          Kortelė iš pažymėto
        </Button>
      </Tooltip>
      <Dialog open={open} onClose={() => setOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Nauja mokymosi kortelė</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            <SelectField label="Rinkinys" testId="card-set" value={setId} onChange={(e) => setSetId(e.target.value)}>
              <option value="">+ Naujas rinkinys</option>
              {sets.map((s) => <option key={s.id} value={s.id}>{s.title}</option>)}
            </SelectField>
            {!setId && (
              <TextField label="Naujo rinkinio pavadinimas" value={newSet} onChange={(e) => setNewSet(e.target.value)}
                         slotProps={{ htmlInput: tid('card-new-set') }} />
            )}
            <TextField label="Klausimas" multiline minRows={2} value={question} onChange={(e) => setQuestion(e.target.value)}
                       slotProps={{ htmlInput: tid('card-question') }} />
            <TextField label="Atsakymas" multiline minRows={3} value={answer} onChange={(e) => setAnswer(e.target.value)}
                       slotProps={{ htmlInput: tid('card-answer') }} />
            <Typography variant="body2" data-testid="card-result" color={result?.ok ? 'success.main' : 'error.main'}>
              {result?.text ?? ''}
            </Typography>
          </Stack>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={() => setOpen(false)}>Uždaryti</Button>
          <Button variant="contained" onClick={save} data-testid="card-save">Sukurti kortelę</Button>
        </DialogActions>
      </Dialog>
    </>
  );
}
