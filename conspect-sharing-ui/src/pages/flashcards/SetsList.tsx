import { useState, type FormEvent } from 'react';
import { Link as RouterLink, useNavigate } from 'react-router-dom';
import {
  Box, Button, Card, CardActionArea, CardActions, CardContent, IconButton, Paper, Stack, Tab, Tabs, TextField, Tooltip, Typography,
} from '@mui/material';
import StyleRounded from '@mui/icons-material/StyleRounded';
import AddRounded from '@mui/icons-material/AddRounded';
import SchoolRounded from '@mui/icons-material/SchoolRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import { api } from '../../api';
import { PageLoader, useAuth } from '../../auth';
import { useConfirm } from '../../confirm';
import { useFlash } from '../../flash';
import { tid } from '../../format';
import { errorMessage, useApi } from '../../useApi';
import type { AdminSetRow, SetRow } from '../../types';
import EmptyState from '../../components/EmptyState';
import PageHeader from '../../components/PageHeader';
import StatusChip from '../../components/StatusChip';

export default function SetsList() {
  const { me } = useAuth();
  const { data, reload } = useApi<SetRow[]>('/api/flashcards');
  const { data: allSets, reload: reloadAll } = useApi<AdminSetRow[]>(me?.admin ? '/api/admin/flashcards' : null);
  const [tab, setTab] = useState<'mine' | 'all'>('mine');
  const navigate = useNavigate();
  const flash = useFlash();
  const confirm = useConfirm();

  const create = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    try {
      const { id } = await api<{ id: string }>('/api/flashcards', { body: { title: new FormData(e.currentTarget).get('title') } });
      navigate(`/flashcards/${id}`);
    } catch (err) {
      flash.error(errorMessage(err));
    }
  };

  const removeSet = async (s: AdminSetRow) => {
    if (!(await confirm('Pašalinti rinkinį?', { confirmLabel: 'Pašalinti' }))) return;
    try {
      await api(`/api/flashcards/${s.id}`, { method: 'DELETE' });
      flash.success('Rinkinys pašalintas.');
      await Promise.all([reload(), reloadAll()]);
    } catch (err) {
      flash.error(errorMessage(err));
    }
  };

  const showTabs = !!me?.admin;
  const showMine = !showTabs || tab === 'mine';

  return (
    <>
      <PageHeader title="Mokymosi kortelės" subtitle="Klausimai ir atsakymai greitam kartojimui." icon={<StyleRounded />} />
      {showTabs && (
        <Tabs value={tab} onChange={(_, value: 'mine' | 'all') => setTab(value)} sx={{ mb: 3 }}>
          <Tab value="mine" label="Mano rinkiniai" data-testid="sets-tab-mine" />
          <Tab value="all" label="Visi rinkiniai" data-testid="sets-tab-all" />
        </Tabs>
      )}

      {showMine && (
        <>
          <Paper variant="outlined" component="form" onSubmit={create} sx={{ p: 2, mb: 3 }}>
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
              <TextField name="title" placeholder="Naujo rinkinio pavadinimas" required slotProps={{ htmlInput: tid('set-title', { maxLength: 200 }) }} />
              <Button type="submit" variant="contained" startIcon={<AddRounded />} sx={{ flexShrink: 0 }} data-testid="set-create">Sukurti rinkinį</Button>
            </Stack>
          </Paper>
          {!data ? <PageLoader /> : data.length === 0 ? <EmptyState>Kortelių rinkinių dar nėra.</EmptyState> : (
            <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', sm: '1fr 1fr', md: 'repeat(3, 1fr)' } }}>
              {data.map((s) => (
                <Card key={s.id} data-testid="set-row" sx={{ display: 'flex', flexDirection: 'column' }}>
                  <CardActionArea component={RouterLink} to={`/flashcards/${s.id}`} sx={{ flexGrow: 1 }}>
                    <CardContent>
                      <Box sx={{ height: 6, width: 48, borderRadius: 3, bgcolor: 'secondary.main', mb: 2 }} />
                      <Typography variant="h5">{s.title}</Typography>
                      <Typography color="text.secondary" sx={{ mt: 0.5 }}>
                        <span data-testid="set-card-count">{s.cardCount}</span> kortelių
                      </Typography>
                    </CardContent>
                  </CardActionArea>
                  <CardActions sx={{ justifyContent: 'space-between', px: 2, pb: 2 }}>
                    <StatusChip status={s.status} label={s.statusLabel} />
                    {s.cardCount > 0 && (
                      <Button size="small" component={RouterLink} to={`/flashcards/${s.id}/study`} startIcon={<SchoolRounded />}>Kartoti</Button>
                    )}
                  </CardActions>
                </Card>
              ))}
            </Box>
          )}
        </>
      )}

      {showTabs && tab === 'all' && (
        !allSets ? <PageLoader /> : allSets.length === 0 ? <EmptyState>Kortelių rinkinių nėra.</EmptyState> : (
          <Stack spacing={1.5} data-testid="all-sets">
            {allSets.map((s) => (
              <Paper key={s.id} variant="outlined" data-testid="admin-set-row" sx={{ p: 2, display: 'flex', alignItems: 'center', gap: 2 }}>
                <Box sx={{ flexGrow: 1, minWidth: 0 }}>
                  <Typography variant="h5" sx={{ wordBreak: 'break-word' }}>{s.title}</Typography>
                  <Typography variant="body2" color="text.secondary">
                    {s.authorName} · <span data-testid="admin-set-card-count">{s.cardCount}</span> kortelių
                  </Typography>
                </Box>
                {s.cardCount > 0 && (
                  <Button component={RouterLink} to={`/flashcards/${s.id}/study`} startIcon={<SchoolRounded />}>Kartoti</Button>
                )}
                <Tooltip title="Pašalinti">
                  <IconButton color="error" aria-label="Pašalinti" data-testid="admin-remove-set" onClick={() => removeSet(s)}>
                    <DeleteOutlineRounded />
                  </IconButton>
                </Tooltip>
              </Paper>
            ))}
          </Stack>
        )
      )}
    </>
  );
}
