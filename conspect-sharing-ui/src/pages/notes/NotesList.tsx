import type { FormEvent } from 'react';
import { Link as RouterLink, useNavigate } from 'react-router-dom';
import { Button, Chip, Link, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField } from '@mui/material';
import EditNoteRounded from '@mui/icons-material/EditNoteRounded';
import AddRounded from '@mui/icons-material/AddRounded';
import { api } from '../../api';
import { PageLoader, useFmt } from '../../auth';
import { useFlash } from '../../flash';
import { tid } from '../../format';
import { errorMessage, useApi } from '../../useApi';
import type { NoteRow } from '../../types';
import EmptyState from '../../components/EmptyState';
import PageHeader from '../../components/PageHeader';
import StatusChip from '../../components/StatusChip';

const DEFAULT_TITLE = 'Naujas konspektas';

export default function NotesList() {
  const { data } = useApi<NoteRow[]>('/api/notes');
  const navigate = useNavigate();
  const flash = useFlash();
  const fmt = useFmt();

  const create = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    try {
      const raw = String(new FormData(e.currentTarget).get('title') ?? '').trim();
      const { id } = await api<{ id: string }>('/api/notes', { body: { title: raw || DEFAULT_TITLE } });
      navigate(`/notes/${id}`);
    } catch (err) {
      flash.error(errorMessage(err));
    }
  };

  return (
    <>
      <PageHeader title="Mano konspektai" subtitle="Rašykite Markdown formatu ir redaguokite kartu su kursiokais realiu laiku."
                  icon={<EditNoteRounded />} />
      <Paper variant="outlined" component="form" onSubmit={create} sx={{ p: 2, mb: 3 }}>
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
          <TextField name="title" placeholder={DEFAULT_TITLE} helperText="Palikite tuščią – bus pavadinimas „Naujas konspektas“. Galutinis pavadinimas nustatomas publikuojant."
                     slotProps={{ htmlInput: { ...tid('note-title', { maxLength: 200 }), autoFocus: true } }} sx={{ flexGrow: 1 }} />
          <Button type="submit" variant="contained" startIcon={<AddRounded />} sx={{ flexShrink: 0 }} data-testid="note-create">
            Naujas konspektas</Button>
        </Stack>
      </Paper>
      {!data ? <PageLoader /> : data.length === 0 ? <EmptyState>Konspektų dar nėra.</EmptyState> : (
        <TableContainer component={Paper} variant="outlined">
          <Table>
            <TableHead><TableRow><TableCell>Pavadinimas</TableCell><TableCell>Autorius</TableCell><TableCell>Būsena</TableCell><TableCell>Atnaujinta</TableCell></TableRow></TableHead>
            <TableBody>
              {data.map((n) => (
                <TableRow key={n.id} hover data-testid="note-row">
                  <TableCell><Link component={RouterLink} to={`/notes/${n.id}`} sx={{ fontWeight: 600 }}>{n.title}</Link></TableCell>
                  <TableCell>{n.authorName} {!n.mine && <Chip size="small" label="bendraautorius" sx={{ ml: 1 }} />}</TableCell>
                  <TableCell><StatusChip status={n.status} label={n.statusLabel} /></TableCell>
                  <TableCell>{fmt.dt(n.updatedAt)}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </TableContainer>
      )}
    </>
  );
}
