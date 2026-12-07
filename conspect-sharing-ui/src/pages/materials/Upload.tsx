import { useRef, useState, type DragEvent, type FormEvent, type KeyboardEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { Box, Button, Checkbox, FormControlLabel, Paper, Stack, TextField, Typography } from '@mui/material';
import CloudUploadRounded from '@mui/icons-material/CloudUploadRounded';
import InsertDriveFileRounded from '@mui/icons-material/InsertDriveFileRounded';
import { api } from '../../api';
import { PageLoader } from '../../auth';
import { useFlash } from '../../flash';
import { fmtSize, tid } from '../../format';
import { errorMessage, useApi } from '../../useApi';
import type { CatalogItem, CatalogTree } from '../../types';
import CatalogSelects, { type CatalogValue } from '../../components/CatalogSelects';
import PageHeader from '../../components/PageHeader';

const PREFS_KEY = 'konspektai.upload.last';
const ACCEPTED = ['pdf', 'docx', 'pptx', 'txt', 'png', 'jpg', 'jpeg'];

/** Paskutiniai pasirinkimai (universitetas…tipas), saugomi naršyklėje; tik tie ID, kurie dar egzistuoja klasifikatoriuje. */
function loadPrefs(tree: CatalogTree): CatalogValue {
  try {
    const raw = JSON.parse(localStorage.getItem(PREFS_KEY) || '{}') as Record<string, unknown>;
    const pick = (list: CatalogItem[], key: string) => {
      const id = raw[key];
      return typeof id === 'string' && list.some((i) => i.id === id) ? id : '';
    };
    return {
      universityId: pick(tree.universities, 'universityId'),
      programId: pick(tree.programs, 'programId'),
      subjectId: pick(tree.subjects, 'subjectId'),
      topicId: pick(tree.topics, 'topicId'),
      typeId: pick(tree.types, 'typeId'),
    };
  } catch {
    return {};
  }
}

const titleFromName = (name: string) => name.replace(/\.[^.]+$/, '').replace(/[_]+/g, ' ').trim();
const extensionOf = (name: string) => name.split('.').pop()?.toLowerCase() ?? '';

export default function Upload() {
  const { data: tree } = useApi<CatalogTree>('/api/catalog/tree');
  if (!tree) return <PageLoader />;
  return <UploadForm tree={tree} />;
}

function UploadForm({ tree }: { tree: CatalogTree }) {
  const navigate = useNavigate();
  const flash = useFlash();
  const inputRef = useRef<HTMLInputElement>(null);
  const [prefs] = useState(() => loadPrefs(tree));
  const [file, setFile] = useState<File | null>(null);
  const [title, setTitle] = useState('');
  const [dragging, setDragging] = useState(false);
  const [busy, setBusy] = useState(false);

  const pickFile = (next: File | null) => {
    setFile(next);
    if (next) setTitle((current) => (current.trim() ? current : titleFromName(next.name)));
  };

  const onDragOver = (e: DragEvent<HTMLElement>) => {
    if (!e.dataTransfer.types.includes('Files')) return;
    e.preventDefault();
    setDragging(true);
  };

  const onDragLeave = (e: DragEvent<HTMLElement>) => {
    if (e.currentTarget.contains(e.relatedTarget as Node | null)) return;
    setDragging(false);
  };

  const onDrop = (e: DragEvent<HTMLElement>) => {
    if (!e.dataTransfer.files.length) return;
    e.preventDefault();
    setDragging(false);
    const dropped = e.dataTransfer.files[0];
    if (!ACCEPTED.includes(extensionOf(dropped.name))) {
      flash.error('Nepalaikomas failo tipas. Leidžiami: PDF, DOCX, PPTX, TXT, PNG, JPG.');
      return;
    }
    // Nukreipiame įvesties lauką į nuvilktą failą, kad FormData jį pasiimtų kaip įprastai.
    const transfer = new DataTransfer();
    transfer.items.add(dropped);
    if (inputRef.current) inputRef.current.files = transfer.files;
    pickFile(dropped);
  };

  const onKeyDown = (e: KeyboardEvent<HTMLFormElement>) => {
    if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
      e.preventDefault();
      e.currentTarget.requestSubmit();
    }
  };

  const submit = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (busy) return;
    const data = new FormData(e.currentTarget);
    // Klasifikaciją įsimename tik po sėkmingo įkėlimo (žr. žemiau).
    const last = Object.fromEntries(['universityId', 'programId', 'subjectId', 'topicId', 'typeId']
      .map((key) => [key, String(data.get(key) ?? '')]));
    for (const key of [...data.keys()]) {
      const value = data.get(key);
      if (value === '' || (value instanceof File && value.size === 0 && !value.name)) data.delete(key);
    }
    setBusy(true);
    try {
      const outcome = await api<{ materialId: string; pendingScan: boolean }>('/api/materials', { form: data });
      try {
        localStorage.setItem(PREFS_KEY, JSON.stringify(last));
      } catch {
        /* privati naršymo sesija – nieko nedarome */
      }
      if (outcome.pendingScan) {
        flash.success('Failas įkeltas, tačiau antivirusinė patikra šiuo metu nepasiekiama – medžiaga bus paskelbta po patikros.', '/materials/mine');
        navigate('/materials/mine');
      } else {
        flash.success('Medžiaga paskelbta.', `/materials/${outcome.materialId}`);
        navigate(`/materials/${outcome.materialId}`);
      }
    } catch (err) {
      flash.error(errorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Box sx={{ maxWidth: 820, mx: 'auto' }}>
      <PageHeader title="Įkelti medžiagą" subtitle="PDF, DOCX, PPTX, TXT, PNG arba JPG iki 50 MB. Failą galite tiesiog nuvilkti į šį puslapį."
                  icon={<CloudUploadRounded />} />
      <Paper variant="outlined" component="form" onSubmit={submit} onKeyDown={onKeyDown}
             onDragOver={onDragOver} onDragLeave={onDragLeave} onDrop={onDrop}
             sx={{ p: { xs: 2.5, md: 4 }, borderColor: dragging ? 'primary.main' : undefined, transition: 'border-color 0.15s' }}>
        <Stack spacing={3}>
          <Box component="label" sx={{
            display: 'flex', alignItems: 'center', gap: 2, p: 3, cursor: 'pointer', borderRadius: 3,
            border: '2px dashed', borderColor: file || dragging ? 'primary.main' : 'divider',
            bgcolor: dragging ? 'action.selected' : 'action.hover',
            '&:hover': { borderColor: 'primary.main' },
          }}>
            <input ref={inputRef} type="file" name="file" hidden accept=".pdf,.docx,.pptx,.txt,.png,.jpg,.jpeg" data-testid="upload-file"
                   onChange={(e) => pickFile(e.target.files?.[0] ?? null)} />
            {file ? <InsertDriveFileRounded color="primary" fontSize="large" /> : <CloudUploadRounded color="primary" fontSize="large" />}
            <Box>
              <Typography sx={{ fontWeight: 600 }}>{file ? file.name : 'Pasirinkite arba nuvilkite failą'}</Typography>
              <Typography variant="body2" color="text.secondary">
                {file ? fmtSize(file.size) : 'Spustelėkite, kad pasirinktumėte failą iš kompiuterio'}
              </Typography>
            </Box>
          </Box>
          <TextField name="title" label="Pavadinimas" value={title} onChange={(e) => setTitle(e.target.value)}
                     slotProps={{ htmlInput: tid('upload-title', { maxLength: 200 }) }} />
          <TextField name="description" label="Aprašymas" multiline minRows={3}
                     slotProps={{ htmlInput: tid('upload-description', { maxLength: 5000 }) }} />
          <CatalogSelects tree={tree} initial={prefs} emptyLabel="— pasirinkite —" />
          <FormControlLabel label="Patvirtinu, kad turiu teisę dalintis šiuo turiniu."
                            control={<Checkbox name="rightsConfirmed" value="true" slotProps={{ input: tid('upload-rights') }} />} />
          <Stack direction="row" spacing={2} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
            <Button type="submit" variant="contained" size="large" disabled={busy} startIcon={<CloudUploadRounded />}
                    data-testid="upload-submit">
              Įkelti ir paskelbti
            </Button>
            <Typography variant="caption" color="text.secondary">arba Ctrl+Enter</Typography>
          </Stack>
        </Stack>
      </Paper>
    </Box>
  );
}
