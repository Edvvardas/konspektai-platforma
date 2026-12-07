import type { FormEvent, ReactElement } from 'react';
import { Link as RouterLink, useNavigate, useSearchParams } from 'react-router-dom';
import {
  Box, Button, Card, CardActionArea, CardContent, Chip, IconButton, Pagination, Paper, Rating, Stack, TextField, Tooltip, Typography,
} from '@mui/material';
import SearchRounded from '@mui/icons-material/SearchRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import FolderRounded from '@mui/icons-material/FolderRounded';
import DescriptionRounded from '@mui/icons-material/DescriptionRounded';
import EditNoteRounded from '@mui/icons-material/EditNoteRounded';
import StyleRounded from '@mui/icons-material/StyleRounded';
import { api } from '../../api';
import { PageLoader, useAuth, useFmt } from '../../auth';
import { useConfirm } from '../../confirm';
import { useFlash } from '../../flash';
import { fmtRating, tid } from '../../format';
import { errorMessage, useApi } from '../../useApi';
import type { CatalogTree, SearchResult } from '../../types';
import CatalogSelects from '../../components/CatalogSelects';
import EmptyState from '../../components/EmptyState';
import PageHeader from '../../components/PageHeader';
import SelectField from '../../components/SelectField';

const FORM_ICONS: Record<string, ReactElement> = {
  FILE: <DescriptionRounded fontSize="small" />, NOTE: <EditNoteRounded fontSize="small" />, FLASHCARDS: <StyleRounded fontSize="small" />,
};

export default function Search() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const fmt = useFmt();
  const { me } = useAuth();
  const flash = useFlash();
  const confirm = useConfirm();
  const { data: tree } = useApi<CatalogTree>('/api/catalog/tree');
  const query = params.toString();
  const { data: result, reload } = useApi<SearchResult>(`/api/materials${query ? '?' + query : ''}`);

  const adminRemove = async (id: string) => {
    if (!(await confirm('Pašalinti medžiagą?', { confirmLabel: 'Pašalinti' }))) return;
    try {
      const response = await api<{ message: string }>(`/api/admin/materials/${id}`, { method: 'DELETE' });
      flash.success(response.message);
      await reload();
    } catch (e) {
      flash.error(errorMessage(e));
    }
  };

  const submit = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const next = new URLSearchParams();
    new FormData(e.currentTarget).forEach((value, key) => {
      if (typeof value === 'string' && value) next.set(key, value);
    });
    navigate(`/materials?${next.toString()}`);
  };

  const goToPage = (page: number) => {
    const next = new URLSearchParams(params);
    next.set('page', String(page));
    navigate(`/materials?${next.toString()}`);
  };

  return (
    <>
      <PageHeader title="Mokymosi medžiaga" subtitle="Konspektai, santraukos ir kortelės pagal jūsų studijų dalykus."
                  icon={<SearchRounded />}
                  actions={<Button component={RouterLink} to="/materials/mine" variant="outlined" startIcon={<FolderRounded />}>Mano medžiaga</Button>} />
      <Paper variant="outlined" component="form" onSubmit={submit} sx={{ p: 2.5, mb: 3 }} key={query}>
        <Stack spacing={2}>
          <TextField name="q" label="Paieška" placeholder="Pavadinimas arba aprašymas" defaultValue={params.get('q') ?? ''}
                     slotProps={{ htmlInput: tid('search-q', { type: 'search' }) }} />
          {tree ? (
            <CatalogSelects tree={tree} emptyLabel="— visi —" columns={3} initial={{
              universityId: params.get('universityId'), programId: params.get('programId'), subjectId: params.get('subjectId'),
              topicId: params.get('topicId'), typeId: params.get('typeId'),
            }} />
          ) : <PageLoader />}
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ alignItems: { sm: 'center' } }}>
            <Box sx={{ minWidth: 220 }}>
              <SelectField name="sort" label="Rikiuoti" testId="search-sort" defaultValue={params.get('sort') ?? 'date'}>
                <option value="date">Naujausi</option>
                <option value="rating">Geriausiai įvertinti</option>
              </SelectField>
            </Box>
            <Box sx={{ flexGrow: 1 }} />
            <Button component={RouterLink} to="/materials">Išvalyti</Button>
            <Button type="submit" variant="contained" startIcon={<SearchRounded />} data-testid="search-submit">Ieškoti</Button>
          </Stack>
        </Stack>
      </Paper>

      {!result ? <PageLoader /> : (
        <>
          <Typography color="text.secondary" sx={{ mb: 1.5 }} data-testid="result-count">Rasta: {result.total}</Typography>
          {result.items.length === 0 && (
            <EmptyState testId="no-results">Pagal pasirinktus kriterijus medžiagos nerasta. Pabandykite pakeisti filtrus.</EmptyState>
          )}
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' } }}>
            {result.items.map((r) => (
              <Card key={r.id} data-testid="result" sx={{ position: 'relative', '&:hover': { borderColor: 'primary.main', boxShadow: 3 } }}>
                <CardActionArea component={RouterLink} to={`/materials/${r.id}`} className="title" sx={{ height: '100%' }}>
                  <CardContent>
                    <Stack direction="row" spacing={1} sx={{ mb: 1, flexWrap: 'wrap' }}>
                      <Chip size="small" icon={FORM_ICONS[r.form]} label={r.formLabel} color="primary" variant="outlined" />
                      <Chip size="small" label={r.typeName} />
                    </Stack>
                    <Typography variant="h5" component="h2" sx={{ mb: 0.5 }}>{r.title}</Typography>
                    {r.path && (
                      <Typography variant="body2" color="text.secondary">
                        {`${r.path.universityName} › ${r.path.programName} › ${r.path.subjectName} › ${r.path.topicName}`}
                      </Typography>
                    )}
                    <Stack direction="row" spacing={1.5} sx={{ mt: 1.5, alignItems: 'center', color: 'text.secondary' }}>
                      <Rating size="small" value={r.ratingAvg} precision={0.5} readOnly />
                      <Typography variant="body2">{fmtRating(r.ratingAvg)} ({r.ratingCount})</Typography>
                      <Typography variant="body2">· {r.authorName} · {fmt.date(r.publishedAt)}</Typography>
                    </Stack>
                  </CardContent>
                </CardActionArea>
                {me?.admin && (
                  <Tooltip title="Pašalinti">
                    <IconButton color="error" size="small" aria-label="Pašalinti" data-testid="admin-remove-material"
                                onClick={(e) => { e.preventDefault(); e.stopPropagation(); adminRemove(r.id); }}
                                sx={{ position: 'absolute', top: 8, right: 8, bgcolor: 'background.paper' }}>
                      <DeleteOutlineRounded fontSize="small" />
                    </IconButton>
                  </Tooltip>
                )}
              </Card>
            ))}
          </Box>
          {result.totalPages > 1 && (
            <Stack sx={{ alignItems: 'center', mt: 3 }}>
              <Pagination count={result.totalPages} page={result.page + 1} color="primary" onChange={(_, p) => goToPage(p - 1)} />
            </Stack>
          )}
        </>
      )}
    </>
  );
}
